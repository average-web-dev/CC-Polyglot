// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.engine.graal;

import dan200.computercraft.core.engine.IMachine;
import dan200.computercraft.core.engine.MachineEnvironment;
import dan200.computercraft.core.engine.MachineException;
import dan200.computercraft.core.engine.MachineResult;
import org.graalvm.polyglot.*;
import org.graalvm.polyglot.io.IOAccess;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Prototype (#83): a computer running on GraalJS instead of Rhino, selected with {@code -Dcc-rhino.engine=graaljs}.
 * <p>
 * It runs its own minimal bios ({@code bios.js} next to this class, not the ROM), which gets the computer's native
 * modules ({@code internal/system}, {@code internal/fs}, {@code internal/screen}, …) through {@link GraalBridge}. Only
 * methods that return at once work: there is no event loop, no async and no replacement for Rhino's continuations
 * yet. After the bios (and {@code /startup.js}) has run, the computer stays on and ignores events.
 * <p>
 * All computers share one {@link Engine}, so parsed code is shared between them. Each computer is a {@link Context}
 * without host access (only our proxies), IO, threads, processes, native or polyglot access. A computer that runs too
 * long without returning is cancelled when the {@link dan200.computercraft.core.computer.TimeoutState} aborts it.
 */
public final class GraalJSMachine implements IMachine {
    private static final Logger LOG = LoggerFactory.getLogger(GraalJSMachine.class);
    private static final String BIOS_NAME = "graal-bios.js";

    private static volatile @Nullable Engine sharedEngine;

    private final MachineEnvironment environment;
    private final Context context;
    private final Source bios;
    private final Runnable timeoutListener;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile boolean cancelled;
    private boolean started;
    private boolean closed;

    public GraalJSMachine(MachineEnvironment environment, InputStream rhinoBios) throws MachineException, IOException {
        this.environment = environment;
        try (var stream = GraalJSMachine.class.getResourceAsStream("bios.js")) {
            if (stream == null) throw new MachineException("Cannot find the GraalJS bios");
            bios = Source.newBuilder("js", new String(stream.readAllBytes(), StandardCharsets.UTF_8), BIOS_NAME).build();
        }

        try {
            context = newContext();
        } catch (PolyglotException | IllegalArgumentException | IllegalStateException e) {
            LOG.error("Cannot create the GraalJS context", e);
            throw new MachineException("Cannot start GraalJS: " + e.getMessage());
        }

        timeoutListener = () -> {
            var timeout = environment.timeout();
            if ((timeout.isSoftAborted() || timeout.isHardAborted()) && running.get()) cancel();
        };
        environment.timeout().addListener(timeoutListener);
    }

    /** The engine shared by every GraalJS computer; created when the first one starts. */
    public static Engine engine() {
        var engine = sharedEngine;
        if (engine != null) return engine;
        synchronized (GraalJSMachine.class) {
            if (sharedEngine == null) {
                long start = System.nanoTime();
                sharedEngine = Engine.newBuilder("js")
                    // Truffle has no JIT on a stock JDK; the interpreter is what we measured (benchmarks/graaljs).
                    // On a GraalVM JDK the JIT needs a compiler of the same version as these jars.
                    .option("engine.WarnInterpreterOnly", "false")
                    .build();
                LOG.info("GraalJS engine {} started in {} ms (Truffle runtime: {})", sharedEngine.getVersion(),
                    (System.nanoTime() - start) / 1_000_000, sharedEngine.getImplementationName());
            }
            return sharedEngine;
        }
    }

    static Context newContext() {
        return Context.newBuilder("js")
            .engine(engine())
            .allowHostAccess(HostAccess.NONE)
            .allowHostClassLookup(className -> false)
            .allowHostClassLoading(false)
            .allowIO(IOAccess.NONE)
            .allowCreateThread(false)
            .allowCreateProcess(false)
            .allowNativeAccess(false)
            .allowPolyglotAccess(PolyglotAccess.NONE)
            .allowEnvironmentAccess(EnvironmentAccess.NONE)
            .allowInnerContextOptions(false)
            // No extra globals beyond ECMAScript: print, printErr, load, loadWithNewGlobal, console, Graal. Java and
            // Packages stay (their options are experimental) but cannot reach any class; the bios deletes them.
            .option("js.print", "false")
            .option("js.load", "false")
            .option("js.console", "false")
            .option("js.graal-builtin", "false")
            .build();
    }

    @Override
    public MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments) {
        if (closed) return MachineResult.GENERIC_ERROR;
        // The prototype has no event loop: the bios runs once, events afterwards are ignored.
        if (started) return MachineResult.OK;
        started = true;

        running.set(true);
        try {
            var bridge = new GraalBridge(context, environment);
            var natives = new LinkedHashMap<String, Object>();
            for (var api : environment.apis()) {
                var module = bridge.module(api);
                for (var name : api.getNames()) natives.put(name, module);
            }
            ProxyExecutable run = args -> {
                var source = Source.newBuilder("js", args[0].asString(), args[1].asString()).buildLiteral();
                return context.eval(source);
            };
            var info = ProxyObject.fromMap(new LinkedHashMap<>(java.util.Map.<String, Object>of(
                "engine", "GraalJS " + context.getEngine().getVersion(),
                "host", environment.hostString()
            )));
            context.eval(bios).execute(ProxyObject.fromMap(natives), run, info);
            return MachineResult.OK;
        } catch (PolyglotException e) {
            if (cancelled || e.isCancelled() || e.isInterrupted()) return MachineResult.TIMEOUT;
            if (e.isHostException()) LOG.error("Native error in the GraalJS bios", e.asHostException());
            return MachineResult.error(describe(e));
        } catch (RuntimeException e) {
            if (cancelled) return MachineResult.TIMEOUT;
            LOG.error("Error running the GraalJS bios", e);
            return MachineResult.error("Internal error: " + e);
        } finally {
            running.set(false);
        }
    }

    private static String describe(PolyglotException e) {
        var location = e.getSourceLocation();
        var message = e.getMessage() == null ? "Unknown error" : e.getMessage();
        return location == null ? message : location.getSource().getName() + ":" + location.getStartLine() + ": " + message;
    }

    /** Stop a script that runs too long. Called from the computer thread's monitor, so it must not block. */
    private void cancel() {
        if (cancelled) return;
        cancelled = true;
        LOG.info("Cancelling a GraalJS computer that ran too long");
        Thread.ofVirtual().name("cc-rhino-graaljs-cancel").start(() -> {
            try {
                context.close(true);
            } catch (RuntimeException e) {
                LOG.warn("Cannot cancel GraalJS context", e);
            }
        });
    }

    @Override
    public void printExecutionState(StringBuilder out) {
        out.append("GraalJS prototype: started=").append(started).append(", running=").append(running.get())
            .append(", cancelled=").append(cancelled).append('\n');
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        environment.timeout().removeListener(timeoutListener);
        try {
            context.close(true);
        } catch (RuntimeException e) {
            LOG.warn("Error closing GraalJS context", e);
        }
    }
}
