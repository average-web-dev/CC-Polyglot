// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host.truffle;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.EnvironmentAccess;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.SandboxPolicy;
import org.graalvm.polyglot.io.FileSystem;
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
 * The Truffle engine shared by every process of every computer (so parsed code is shared), and the sandbox of a
 * process's context: {@code benchmarks/graaljs/GATES.md} (git tag {@code graaljs-eval}), gate 1. A Truffle language
 * adds its own options ({@code js.*}) to the builder of {@link #newContext}.
 * <p>
 * The policy is {@link SandboxPolicy#TRUSTED} with our own hardening (decided by the user, 2026-12-08):
 * {@link SandboxPolicy#CONSTRAINED} refuses the limit options, {@code js.timezone} and the switches of the
 * non-standard builtins, which the sandbox needs more than Truffle's own validation of the policy. Everything
 * {@code CONSTRAINED} would check is set by hand, and {@code SandboxSuite} checks the result. The limits are the
 * languages' own options: Truffle's language-neutral ones ({@code sandbox.*}) need Oracle GraalVM.
 */
public final class TruffleEngine {
    private static final Logger LOG = LoggerFactory.getLogger(TruffleEngine.class);

    private static final Pattern GRAALVM_VENDOR = Pattern.compile("GraalVM (?:CE )?(\\d+(?:\\.\\d+)*)");

    private static volatile @Nullable Engine shared;

    private TruffleEngine() {
    }

    /** The engine shared by every Truffle process; created when the first one starts. */
    public static Engine engine() {
        var engine = shared;
        if (engine != null) return engine;
        synchronized (TruffleEngine.class) {
            if (shared == null) {
                var start = System.nanoTime();
                var log = new LogStream("engine");
                shared = Engine.newBuilder()
                    .sandbox(SandboxPolicy.TRUSTED)
                    .out(log).err(log)
                    // Without a GraalVM JDK (or with a GraalVM newer than the bundled Truffle) Truffle runs in its
                    // interpreter; the diagnostic below says so once, instead of a warning per context.
                    .option("engine.WarnInterpreterOnly", "false")
                    .build();
                diagnose(shared, (System.nanoTime() - start) / 1_000_000);
            }
            return shared;
        }
    }

    /**
     * The builder of a new context for one process of {@code language}, on the shared engine and with the sandbox's
     * options. {@code out} receives what the language itself prints; {@code files} is the only file system it sees
     * (the computer's mounts, read-only), for its module loader.
     */
    public static Context.Builder newContext(String language, OutputStream out, FileSystem files) {
        return Context.newBuilder(language)
            .engine(engine())
            .sandbox(SandboxPolicy.TRUSTED)
            // The limit options and the switches of the non-standard builtins are experimental.
            .allowExperimentalOptions(true)
            // No host access at all: scripts only see what the bridge builds as guest values.
            .allowHostAccess(HostAccess.NONE)
            .allowHostClassLookup(className -> false)
            .allowHostClassLoading(false)
            // No host files and no sockets: modules come from the computer's own file system, read-only.
            .allowIO(IOAccess.newBuilder().fileSystem(files).allowHostSocketAccess(false).build())
            .allowCreateThread(false)
            .allowCreateProcess(false)
            .allowNativeAccess(false)
            .allowPolyglotAccess(PolyglotAccess.NONE)
            .allowEnvironmentAccess(EnvironmentAccess.NONE)
            .allowInnerContextOptions(false)
            // A value of one process can never be passed into another process's context.
            .allowValueSharing(false)
            .in(InputStream.nullInputStream())
            .out(out).err(out);
    }

    /**
     * Startup diagnostic: the Truffle runtime, the versions, and why there is no JIT. Truffle uses a GraalVM JDK's
     * compiler only if it fits the bundled Truffle; otherwise it falls back to its interpreter without an error.
     */
    private static void diagnose(Engine engine, long ms) {
        var runtime = engine.getImplementationName();
        var loader = TruffleEngine.class.getClassLoader();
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
            LOG.info("GraalJS runs without a JIT: this JDK is not a GraalVM (see projects/docs/src/guide/performance.md)");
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

    /** What a Truffle language prints itself (warnings), line by line into the log. */
    public static final class LogStream extends OutputStream {
        private final String source;
        private final ByteArrayOutputStream line = new ByteArrayOutputStream();

        public LogStream(String source) {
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
