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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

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
                diagnose(sharedEngine, (System.nanoTime() - start) / 1_000_000);
            }
            return sharedEngine;
        }
    }

    /**
     * Startup diagnostic: the Truffle runtime, the versions, and why there is no JIT. Truffle uses a GraalVM JDK's
     * compiler only if it has the same version as the bundled GraalJS; otherwise it falls back to its interpreter
     * without an error.
     */
    private static void diagnose(Engine engine, long ms) {
        var runtime = engine.getImplementationName();
        var graalvm = graalvmVersion();
        var loader = GraalJSMachine.class.getClassLoader();
        LOG.info("GraalJS engine {} started in {} ms (Truffle runtime: {}) on Java {} ({}), class loader {}", engine.getVersion(),
            ms, runtime, Runtime.version(), System.getProperty("java.vendor.version", System.getProperty("java.vendor")),
            loader == null ? "boot" : loader.getName() == null ? loader.getClass().getName() : loader.getName());
        if (!"Interpreted".equals(runtime)) return;
        if (graalvm != null) {
            // Truffle's rule (HotSpotTruffleRuntimeAccess, with libgraal): its minimum compiler version <= the JDK's
            // compiler <= the polyglot version, compared as major.minor. The minimum is 25.1 from polyglot 25.1 on.
            LOG.warn("GraalJS runs without its JIT: this JDK is GraalVM {}, but the mod bundles GraalJS {}. Truffle needs a "
                + "GraalVM that is not newer than the bundled GraalJS (and at least 25.1 for GraalJS 25.1 and later); "
                + "use a matching GraalVM, or a build of the mod with GraalJS {} (-PgraaljsVersion={}).",
                graalvm, engine.getVersion(), graalvm, graalvm);
        } else {
            LOG.info("GraalJS runs without a JIT: this JDK is not a GraalVM (see doc/guides/performance.md)");
        }
    }

    private static final Pattern GRAALVM_VENDOR = Pattern.compile("GraalVM (?:CE )?(\\d+(?:\\.\\d+)*)");

    /** The GraalVM release of this JDK (e.g. 25.0.4), or null on another JDK. */
    static @Nullable String graalvmVersion() {
        var javaHome = System.getProperty("java.home");
        if (javaHome != null) {
            try {
                for (var line : Files.readAllLines(Path.of(javaHome, "release"))) {
                    if (line.startsWith("GRAALVM_VERSION=")) return line.substring("GRAALVM_VERSION=".length()).replace("\"", "");
                }
            } catch (IOException | RuntimeException e) {
                // No release file: fall back to the vendor version below.
            }
        }
        var matcher = GRAALVM_VENDOR.matcher(System.getProperty("java.vendor.version", ""));
        return matcher.find() ? matcher.group(1) : null;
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
