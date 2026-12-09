// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.core.CoreConfig;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.EnvironmentAccess;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.SandboxPolicy;
import org.graalvm.polyglot.io.IOAccess;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * The GraalJS engine shared by every process of every computer (so parsed code is shared), and the options of a
 * process's context: the sandbox of {@code benchmarks/graaljs/GATES.md}, gate 1.
 * <p>
 * The policy is {@link SandboxPolicy#TRUSTED} with our own hardening (decided by the user, 2026-12-08):
 * {@link SandboxPolicy#CONSTRAINED} refuses the limit options, {@code js.timezone} and the switches of the
 * non-standard builtins, which the sandbox needs more than Truffle's own validation of the policy. Everything
 * {@code CONSTRAINED} would check is set by hand, and {@code SandboxSuite} checks the result.
 */
public final class GraalEngine {
    private static final Logger LOG = LoggerFactory.getLogger(GraalEngine.class);

    /**
     * The most arguments {@code apply}, {@code Reflect.apply} and spread calls take, as on Rhino
     * ({@code JSMachine.MAX_APPLY_ARGUMENTS}).
     */
    static final int MAX_APPLY_ARGUMENTS = 500_000;

    private static final Pattern GRAALVM_VENDOR = Pattern.compile("GraalVM (?:CE )?(\\d+(?:\\.\\d+)*)");

    private static volatile @Nullable Engine shared;

    private GraalEngine() {
    }

    /** The engine shared by every GraalJS process; created when the first one starts. */
    public static Engine engine() {
        var engine = shared;
        if (engine != null) return engine;
        synchronized (GraalEngine.class) {
            if (shared == null) {
                var start = System.nanoTime();
                var log = new LogStream("engine");
                shared = Engine.newBuilder("js")
                    .sandbox(SandboxPolicy.TRUSTED)
                    .out(log).err(log)
                    // Without a GraalVM JDK (or with a GraalVM newer than the bundled GraalJS) Truffle runs in its
                    // interpreter; the diagnostic below says so once, instead of a warning per context.
                    .option("engine.WarnInterpreterOnly", "false")
                    .build();
                diagnose(shared, (System.nanoTime() - start) / 1_000_000);
            }
            return shared;
        }
    }

    /**
     * Create the shared engine and run some modern JS in a throwaway context, so that Truffle's and GraalJS's classes
     * are loaded and initialised before the first process starts.
     */
    static void warmUp() {
        try (var context = newContext(OutputStream.nullOutputStream(), org.graalvm.polyglot.io.FileSystem.newDenyIOFileSystem())) {
            context.eval("js", WARM_UP_SCRIPT);
        }
    }

    private static final String WARM_UP_SCRIPT = """
        class Counter { #n = 0; static of(n) { let c = new Counter(); c.#n = n; return c; } get n() { return this.#n; } }
        async function* count(n) { for (let i = 0; i < n; i++) yield Counter.of(i).n; }
        let seen = [];
        (async () => { for await (let n of count(3)) seen.push({ n, s: `${n}`.padStart(2, '0') }); })();
        JSON.stringify([...new Map([['a', 1]])].concat(seen, [/w(ar)m/.exec('warm')?.[1]]));
        """;

    /**
     * A new context for one process, with the sandbox's options. {@code out} receives what GraalJS itself prints;
     * {@code modules} is the only file system it sees (the computer's mounts, read-only), for its module loader.
     */
    static Context newContext(OutputStream out, org.graalvm.polyglot.io.FileSystem modules) {
        return Context.newBuilder("js")
            .engine(engine())
            .sandbox(SandboxPolicy.TRUSTED)
            // The limit options and the switches of the non-standard builtins are experimental.
            .allowExperimentalOptions(true)
            // No host access at all: scripts only see what the bridge builds as JS values.
            .allowHostAccess(HostAccess.NONE)
            .allowHostClassLookup(className -> false)
            .allowHostClassLoading(false)
            // No host files and no sockets: modules come from the computer's own file system, read-only.
            .allowIO(IOAccess.newBuilder().fileSystem(modules).allowHostSocketAccess(false).build())
            .allowCreateThread(false)
            .allowCreateProcess(false)
            .allowNativeAccess(false)
            .allowPolyglotAccess(PolyglotAccess.NONE)
            .allowEnvironmentAccess(EnvironmentAccess.NONE)
            .allowInnerContextOptions(false)
            // A value of one process can never be passed into another process's context.
            .allowValueSharing(false)
            .in(InputStream.nullInputStream())
            .out(out).err(out)
            // No extra globals beyond ECMAScript (print, load, console, Polyglot, Java packages, Atomics.wait).
            .option("js.print", "false")
            .option("js.load", "false")
            .option("js.console", "false")
            .option("js.polyglot-builtin", "false")
            .option("js.polyglot-evalfile", "false")
            .option("js.java-package-globals", "false")
            .option("js.agent-can-block", "false")
            // require() of an ES module evaluates a module whose result is the namespace (GraalJSBinding.importSync); off,
            // the evaluation throws the module's error there and then.
            .option("js.esm-eval-returns-exports", "false")
            // The runtime takes Graal.setUnhandledPromiseRejectionHandler and deletes Graal (runtime.js).
            .option("js.graal-builtin", "true")
            .option("js.unhandled-rejections", "handler")
            // The host's locale and time zone are not the script's business.
            .option("js.locale", "en-US")
            .option("js.timezone", "UTC")
            // A single operation must not allocate an arbitrary amount of memory (#19): longer strings, larger buffers
            // and apply with a huge array-like throw a catchable RangeError, as on Rhino.
            .option("js.string-length-limit", Integer.toString(CoreConfig.jsMaxStringLength))
            .option("js.max-typed-array-length", Integer.toString(CoreConfig.jsMaxArrayBufferSize))
            .option("js.max-apply-argument-length", Integer.toString(MAX_APPLY_ARGUMENTS))
            .build();
    }

    /**
     * Startup diagnostic: the Truffle runtime, the versions, and why there is no JIT. Truffle uses a GraalVM JDK's
     * compiler only if it fits the bundled GraalJS; otherwise it falls back to its interpreter without an error.
     */
    private static void diagnose(Engine engine, long ms) {
        var runtime = engine.getImplementationName();
        var loader = GraalEngine.class.getClassLoader();
        LOG.info("GraalJS engine {} started in {} ms (Truffle runtime: {}) on Java {} ({}), class loader {}", engine.getVersion(),
            ms, runtime, Runtime.version(), System.getProperty("java.vendor.version", System.getProperty("java.vendor")),
            loader == null ? "boot" : loader.getName() == null ? loader.getClass().getName() : loader.getName());
        if (!"Interpreted".equals(runtime)) return;
        var graalvm = graalvmVersion();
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

    /** The GraalVM release of this JDK (e.g. 25.6.5.1), or null on another JDK. */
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

    /** What GraalJS prints itself (warnings), line by line into the log. */
    static final class LogStream extends OutputStream {
        private final String source;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        LogStream(String source) {
            this.source = source;
        }

        @Override
        public synchronized void write(int b) {
            if (b == '\n') {
                flushLine();
            } else if (line.size() < 4096) {
                line.write(b);
            }
        }

        @Override
        public synchronized void flush() {
            if (line.size() > 0) flushLine();
        }

        private void flushLine() {
            LOG.warn("GraalJS ({}): {}", source, line.toString(StandardCharsets.UTF_8));
            line.reset();
        }
    }
}
