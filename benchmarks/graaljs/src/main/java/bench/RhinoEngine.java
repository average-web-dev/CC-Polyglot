// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package bench;

import org.mozilla.javascript.*;
import org.mozilla.javascript.optimizer.ClassCompiler;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.SynchronousQueue;

/**
 * Rhino configured as {@code JSMachine.CCContextFactory} does: interpreter mode (or compiled mode for the
 * {@code rhino-opt9} variant), ES version, instruction observer every 10 000 instructions, interpreter stack depth 2 000,
 * string / ArrayBuffer / apply limits, deny-all ClassShutter, safe standard objects in a {@code TopLevel},
 * little-endian typed arrays. One {@link Context} per context, entered around every operation like
 * {@code JSMachine.handleEvent}.
 *
 * <p>How modules (and the loader) are compiled, {@link Scripts}: per context, as {@code JSRequire} does today; or once
 * per JVM and shared by every context ({@code shared}: compiled on first use; {@code aot}: classes generated ahead of
 * time by Rhino's {@link ClassCompiler} and loaded from disk). A shared script is executed in each context's scope, so
 * only the scope objects and the function objects are per context.
 *
 * <p>On {@code rhino_1_9_backports} there are only two modes: {@code setOptimizationLevel(n)} is
 * {@code setInterpretedMode(n < 0)}, so every level from 0 to 9 generates the same bytecode.
 */
final class RhinoEngine implements Engine {
    private static final List<String> REMOVED_GLOBALS = List.of("Continuation", "Script", "With", "Call", "__GeneratorFunction");
    private static final String LOADER_PATH = "loader.js";

    enum Scripts { PER_CONTEXT, SHARED, AOT }

    private final Sources sources;
    private final int optimizationLevel;
    private final Scripts scripts;
    private final Factory factory = new Factory();
    private final ConcurrentHashMap<String, Script> shared = new ConcurrentHashMap<>();
    private final Map<String, String> aotIndex = new HashMap<>();
    private final ClassLoader aotLoader;
    private volatile boolean aborted;

    RhinoEngine(Sources sources, int optimizationLevel) {
        this(sources, optimizationLevel, Scripts.PER_CONTEXT, null);
    }

    RhinoEngine(Sources sources, int optimizationLevel, Scripts scripts, Path aotDir) {
        this.sources = sources;
        this.optimizationLevel = optimizationLevel;
        this.scripts = scripts;
        if (scripts == Scripts.AOT) {
            try {
                for (var line : Files.readAllLines(aotDir.resolve("index.tsv"))) {
                    var parts = line.split("\t");
                    aotIndex.put(parts[0], parts[1]);
                }
                aotLoader = new URLClassLoader(new java.net.URL[]{ aotDir.toUri().toURL() }, RhinoEngine.class.getClassLoader());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        } else {
            aotLoader = null;
        }
    }

    /** The script for a module (or the loader), compiled once per JVM; only for {@code SHARED} and {@code AOT}. */
    private Script sharedScript(Context cx, String path, String text) {
        if (scripts == Scripts.SHARED) return shared.computeIfAbsent(path, p -> cx.compileString(text, p, 1, null));
        var className = aotIndex.get(path);
        if (className == null) throw new IllegalStateException("not precompiled: " + path);
        return shared.computeIfAbsent(className, c -> loadAot(cx, c));
    }

    /** Instantiates a script from the classes ClassCompiler generated (what Codegen.defineClass does at run time). */
    @SuppressWarnings("unchecked")
    private Script loadAot(Context cx, String className) {
        try {
            // The "Main" class's static initializer builds the descriptors and stores them in the script class.
            Class.forName(className + "Main", true, aotLoader);
            var cls = Class.forName(className, true, aotLoader);
            var descriptors = (JSDescriptor<?>[]) cls.getField("_descriptors").get(null);
            for (var m : cls.getDeclaredMethods()) {
                if (m.getName().equals("_reInit")) {
                    m.setAccessible(true);
                    m.invoke(null, cx);
                } else if (m.getName().equals("_qInit")) {
                    m.setAccessible(true);
                    m.invoke(null);
                }
            }
            return JSFunction.createScript((JSDescriptor<JSScript>) descriptors[0], null, null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot load " + className, e);
        }
    }

    /**
     * Compiles every module {@code sources} knows, the loader and the module wrapper included, to class files in
     * {@code out} (plus {@code index.tsv}: module path → class name). Returns {modules, failed, class files, bytes}.
     */
    static long[] precompile(Sources sources, Path out) throws IOException {
        var engine = new RhinoEngine(sources, 9);
        var cx = engine.factory.enterContext();
        try {
            var env = new CompilerEnvirons();
            env.initFromContext(cx);
            var compiler = new ClassCompiler(env);
            var index = new ArrayList<String>();
            var texts = new java.util.LinkedHashMap<String, String>();
            texts.put(LOADER_PATH, LOADER_JS);
            for (var path : sources.allModulePaths()) texts.put(path, WRAP_PREFIX + sources.read(path) + WRAP_SUFFIX);
            var classByText = new HashMap<String, String>();
            long modules = 0, failed = 0, files = 0, bytes = 0;
            for (var entry : texts.entrySet()) {
                var existing = classByText.get(entry.getValue());
                if (existing != null) {
                    index.add(entry.getKey() + "\t" + existing);
                    continue;
                }
                var className = "aot.M" + modules++;
                Object[] classes;
                try {
                    classes = compiler.compileToClassFiles(entry.getValue(), entry.getKey(), 1, className);
                } catch (RuntimeException e) {
                    System.err.println("cannot compile " + entry.getKey() + ": " + e);
                    failed++;
                    continue;
                }
                for (int i = 0; i < classes.length; i += 2) {
                    var file = out.resolve(((String) classes[i]).replace('.', '/') + ".class");
                    Files.createDirectories(file.getParent());
                    Files.write(file, (byte[]) classes[i + 1]);
                    files++;
                    bytes += ((byte[]) classes[i + 1]).length;
                }
                classByText.put(entry.getValue(), className);
                index.add(entry.getKey() + "\t" + className);
            }
            Files.write(out.resolve("index.tsv"), index);
            return new long[]{ modules, failed, files, bytes };
        } finally {
            Context.exit();
        }
    }

    /** What {@code Context.getOptimizationLevel()} reports after {@code setOptimizationLevel(level)}. */
    static int effectiveOptimizationLevel(int level) {
        var cx = new ContextFactory().enterContext();
        try {
            cx.setOptimizationLevel(level);
            return cx.getOptimizationLevel();
        } finally {
            Context.exit();
        }
    }

    @Override
    public List<String> suspendModes() {
        return optimizationLevel < 0 ? List.of("continuation", "await", "vthread") : List.of("await", "vthread");
    }

    @Override
    public Ctx newContext() {
        return new RhinoCtx();
    }

    @Override
    public void close() {
    }

    private final class Factory extends ContextFactory {
        @Override
        @SuppressWarnings("deprecation")
        protected Context makeContext() {
            var cx = super.makeContext();
            cx.setOptimizationLevel(optimizationLevel);
            cx.setLanguageVersion(Context.VERSION_ECMASCRIPT);
            cx.setInstructionObserverThreshold(10_000);
            // Only the interpreter has this limit (compiled code uses the Java stack).
            if (optimizationLevel < 0) cx.setMaximumInterpreterStackDepth(2_000);
            cx.setMaximumStringLength(32 * 1024 * 1024);
            cx.setMaximumArrayBufferLength(64 * 1024 * 1024);
            cx.setMaximumArgumentsLength(500_000);
            cx.setClassShutter(className -> false);
            return cx;
        }

        @Override
        protected boolean hasFeature(Context cx, int featureIndex) {
            if (featureIndex == Context.FEATURE_LITTLE_ENDIAN) return true;
            return super.hasFeature(cx, featureIndex);
        }

        @Override
        protected void observeInstructionCount(Context cx, int instructionCount) {
            // The same cheap check JSMachine makes (a volatile flag of TimeoutState); never set here.
            if (aborted) throw new EvaluatorException("Too long without yielding");
        }
    }

    @FunctionalInterface
    private interface Body {
        Object call(Context cx, Object[] args) throws Exception;
    }

    @SuppressWarnings("serial")
    private static final class HostFn extends BaseFunction {
        private final Body body;

        HostFn(Body body) {
            this.body = body;
        }

        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            try {
                return body.call(cx, args);
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    private final class RhinoCtx implements Ctx {
        private final Context cx;
        private final ScriptableObject scope;
        private final Function require;

        RhinoCtx() {
            cx = factory.enterContext();
            try {
                scope = (ScriptableObject) cx.initSafeStandardObjects(new TopLevel());
                for (var name : REMOVED_GLOBALS) ScriptableObject.deleteProperty(scope, name);
                var read = new HostFn((c, a) -> sources.read(Context.toString(a[0])));
                HostFn compile;
                Function loader;
                if (scripts == Scripts.PER_CONTEXT) {
                    compile = new HostFn((c, a) -> c.compileFunction(scope,
                        "function (module, exports, require, __filename, __dirname) {" + Context.toString(a[0]) + "\n}",
                        Context.toString(a[1]), 1, null));
                    loader = (Function) cx.evaluateString(scope, LOADER_JS, LOADER_PATH, 1, null);
                } else {
                    compile = new HostFn((c, a) -> sharedScript(c, Context.toString(a[1]), WRAP_PREFIX + Context.toString(a[0]) + WRAP_SUFFIX)
                        .exec(c, scope, scope));
                    loader = (Function) sharedScript(cx, LOADER_PATH, LOADER_JS).exec(cx, scope, scope);
                }
                require = (Function) loader.call(cx, scope, scope, new Object[]{ read, compile });
            } finally {
                Context.exit();
            }
        }

        private <T> T entered(java.util.function.Supplier<T> body) {
            factory.enterContext(cx);
            try {
                return body.get();
            } finally {
                Context.exit();
            }
        }

        @Override
        public Object require(String id) {
            return entered(() -> require.call(cx, scope, scope, new Object[]{ id }));
        }

        @Override
        public Object requireUncached(String id) {
            return entered(() -> ((Function) ScriptableObject.getProperty(require, "uncached")).call(cx, scope, scope, new Object[]{ id }));
        }

        @Override
        public double run(Object module) {
            return entered(() -> {
                var exports = (Scriptable) module;
                var run = (Function) ScriptableObject.getProperty(exports, "run");
                var result = run.call(cx, scope, exports, new Object[0]);
                cx.processMicrotasks();
                if (result instanceof Scriptable state) {
                    if (!Boolean.TRUE.equals(ScriptableObject.getProperty(state, "done"))) {
                        throw new IllegalStateException("async workload did not finish");
                    }
                    return Context.toNumber(ScriptableObject.getProperty(state, "value"));
                }
                return Context.toNumber(result);
            });
        }

        @Override
        public long suspendResume(String mode, int n) throws Exception {
            return switch (mode) {
                case "continuation" -> continuation(n);
                case "await" -> await(n);
                case "vthread" -> vthread(n);
                default -> throw new IllegalArgumentException(mode);
            };
        }

        /** What a blocking native call does today: capture a continuation, resume it with the result. */
        private long continuation(int n) {
            return entered(() -> {
                var suspend = new HostFn((c, a) -> {
                    var pending = c.captureContinuation();
                    pending.setApplicationState(a[0]);
                    throw pending;
                });
                ScriptableObject.putProperty(scope, "__suspend", suspend);
                var loop = (Function) cx.evaluateString(scope,
                    "(function (n) { var s = 0; for (var i = 0; i < n; i++) s += __suspend(i); return s; })", "cont.js", 1, null);
                long start = System.nanoTime();
                Object result;
                try {
                    result = cx.callFunctionWithContinuations(loop, scope, new Object[]{ n });
                } catch (ContinuationPending first) {
                    var pending = first;
                    while (true) {
                        try {
                            result = cx.resumeContinuation(pending.getContinuation(), scope, 1);
                            break;
                        } catch (ContinuationPending next) {
                            pending = next;
                        }
                    }
                }
                long elapsed = System.nanoTime() - start;
                if (Context.toNumber(result) != n) throw new IllegalStateException("bad result " + result);
                return elapsed;
            });
        }

        /** The promise flavour: an async function awaits promises the host resolves in later calls. */
        private long await(int n) {
            var module = (Scriptable) require("/bench/suspend");
            return entered(() -> {
                var start = (Function) ScriptableObject.getProperty(module, "start");
                var resume = (Function) ScriptableObject.getProperty(module, "resume");
                long t0 = System.nanoTime();
                start.call(cx, scope, module, new Object[]{ n });
                cx.processMicrotasks();
                for (int i = 0; i < n; i++) {
                    resume.call(cx, scope, module, new Object[]{ 1 });
                    cx.processMicrotasks();
                }
                long elapsed = System.nanoTime() - t0;
                if (Context.toNumber(ScriptableObject.getProperty(module, "result")) != n) throw new IllegalStateException("await loop did not finish");
                return elapsed;
            });
        }

        /** Design (b) on Rhino (#40): the context runs on a virtual thread that parks in the host call. */
        private long vthread(int n) throws Exception {
            var requests = new SynchronousQueue<Object>();
            var responses = new SynchronousQueue<Object>();
            Function loop = entered(() -> {
                ScriptableObject.putProperty(scope, "__block", new HostFn((c, a) -> {
                    requests.put(a[0]);
                    return responses.take();
                }));
                return (Function) cx.evaluateString(scope,
                    "(function (n) { var s = 0; for (var i = 0; i < n; i++) s += __block(i); return s; })", "block.js", 1, null);
            });
            var result = new Object[1];
            long start = System.nanoTime();
            var thread = Thread.ofVirtual().start(() -> result[0] = entered(() -> loop.call(cx, scope, scope, new Object[]{ n })));
            for (int i = 0; i < n; i++) {
                requests.take();
                responses.put(1);
            }
            thread.join();
            long elapsed = System.nanoTime() - start;
            if (Context.toNumber(result[0]) != n) throw new IllegalStateException("bad result " + result[0]);
            return elapsed;
        }

        @Override
        public Blocked startBlocking(Object module) throws InterruptedException {
            var ready = new SynchronousQueue<Object>();
            var go = new SynchronousQueue<Boolean>();
            Function loop = entered(() -> {
                ScriptableObject.putProperty(scope, "__wait", new HostFn((c, a) -> {
                    ready.put(Boolean.TRUE);
                    return go.take();
                }));
                return (Function) cx.evaluateString(scope, BLOCKING_LOOP_JS, "blocking.js", 1, null);
            });
            var thread = Thread.ofVirtual().start(() -> entered(() -> loop.call(cx, scope, scope, new Object[]{ module })));
            return Blocked.start(thread, ready, go);
        }

        @Override
        public void close() {
            // Nothing to release: a Rhino context is garbage once unreferenced (JSMachine.close does not exit it either).
        }
    }
}
