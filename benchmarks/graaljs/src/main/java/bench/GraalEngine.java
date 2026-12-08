// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package bench;

import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.ResourceLimits;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.management.ExecutionListener;
import org.graalvm.polyglot.proxy.ProxyExecutable;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.SynchronousQueue;

/**
 * GraalJS through the polyglot API: one shared {@link org.graalvm.polyglot.Engine} (so parsed code is shared between
 * contexts), one {@link Context} per context with {@code HostAccess.NONE}; host functions are
 * {@link ProxyExecutable}s. Module {@link Source}s are created once per path and reused by every context.
 */
final class GraalEngine implements Engine {
    private final Sources sources;
    private final org.graalvm.polyglot.Engine engine;
    private final ConcurrentHashMap<String, Source> compiled = new ConcurrentHashMap<>();
    private final Source loaderSource;
    private final ResourceLimits limits;
    private volatile boolean paused;

    /**
     * @param instrument What design (b) would add to every process: {@code none}; {@code limit}, a statement limit
     *                   (the hard abort; reset before every call, as it would be per event); {@code listener}, a
     *                   statement {@link ExecutionListener} that could park the thread for SIGSTOP (never pauses here).
     */
    GraalEngine(Sources sources, String instrument) {
        this.sources = sources;
        // -Dbench.warnInterpreterOnly=true lets Truffle warn when it runs without a JIT (to check a GraalVM JDK).
        engine = org.graalvm.polyglot.Engine.newBuilder("js")
            .option("engine.WarnInterpreterOnly", System.getProperty("bench.warnInterpreterOnly", "false"))
            .build();
        System.err.println("GraalJS " + engine.getVersion() + ", Truffle runtime: " + engine.getImplementationName());
        loaderSource = Source.create("js", LOADER_JS);
        limits = instrument.equals("limit") ? ResourceLimits.newBuilder().statementLimit(1_000_000_000L, null).build() : null;
        if (instrument.equals("listener")) {
            ExecutionListener.newBuilder().statements(true).onEnter(event -> {
                if (paused) Thread.onSpinWait();
            }).attach(engine);
        }
    }

    /** "Interpreted" without a JIT (a stock JDK), otherwise the name of the optimizing runtime. */
    String runtimeName() {
        return engine.getImplementationName();
    }

    @Override
    public List<String> suspendModes() {
        return List.of("await", "vthread");
    }

    @Override
    public Ctx newContext() {
        return new GraalCtx();
    }

    @Override
    public void close() {
        engine.close();
    }

    private Source moduleSource(String path, String text) {
        return compiled.computeIfAbsent(path, p -> Source.newBuilder("js", WRAP_PREFIX + text + WRAP_SUFFIX, p).buildLiteral());
    }

    private final class GraalCtx implements Ctx {
        private final Context context;
        private final Value require;

        GraalCtx() {
            var builder = Context.newBuilder("js").engine(engine).allowHostAccess(HostAccess.NONE);
            if (limits != null) builder.resourceLimits(limits);
            context = builder.build();
            ProxyExecutable read = a -> sources.read(a[0].asString());
            ProxyExecutable compile = a -> context.eval(moduleSource(a[1].asString(), a[0].asString()));
            require = context.eval(loaderSource).execute(read, compile);
        }

        @Override
        public Object require(String id) {
            return require.execute(id);
        }

        @Override
        public Object requireUncached(String id) {
            return require.getMember("uncached").execute(id);
        }

        @Override
        public double run(Object module) {
            if (limits != null) context.resetLimits();
            var result = ((Value) module).getMember("run").execute();
            // Promise jobs have run by now: GraalJS drains them at the end of every host-to-guest call.
            if (result.hasMember("done")) {
                if (!result.getMember("done").asBoolean()) throw new IllegalStateException("async workload did not finish");
                return result.getMember("value").asDouble();
            }
            return result.asDouble();
        }

        @Override
        public long suspendResume(String mode, int n) throws Exception {
            return switch (mode) {
                case "await" -> await(n);
                case "vthread" -> vthread(n);
                default -> throw new IllegalArgumentException(mode);
            };
        }

        private long await(int n) {
            var module = (Value) require("/bench/suspend");
            var start = module.getMember("start");
            var resume = module.getMember("resume");
            long t0 = System.nanoTime();
            start.execute(n);
            for (int i = 0; i < n; i++) resume.execute(1);
            long elapsed = System.nanoTime() - t0;
            if (module.getMember("result").asInt() != n) throw new IllegalStateException("await loop did not finish");
            return elapsed;
        }

        /** Design (b): the context runs on a virtual thread that parks in the host call. */
        private long vthread(int n) throws Exception {
            var requests = new SynchronousQueue<Object>();
            var responses = new SynchronousQueue<Object>();
            context.getBindings("js").putMember("__block", (ProxyExecutable) a -> {
                try {
                    requests.put(Boolean.TRUE);
                    return responses.take();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });
            var loop = context.eval("js", "(function (n) { var s = 0; for (var i = 0; i < n; i++) s += __block(i); return s; })");
            var result = new int[1];
            long start = System.nanoTime();
            var thread = Thread.ofVirtual().start(() -> result[0] = loop.execute(n).asInt());
            for (int i = 0; i < n; i++) {
                requests.take();
                responses.put(1);
            }
            thread.join();
            long elapsed = System.nanoTime() - start;
            if (result[0] != n) throw new IllegalStateException("bad result " + result[0]);
            return elapsed;
        }

        /** The statement limit is not reset between events here: the context stays entered on its thread. */
        @Override
        public Blocked startBlocking(Object module) throws InterruptedException {
            var ready = new SynchronousQueue<Object>();
            var go = new SynchronousQueue<Boolean>();
            context.getBindings("js").putMember("__wait", (ProxyExecutable) a -> {
                try {
                    ready.put(Boolean.TRUE);
                    return go.take();
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
            });
            var loop = context.eval("js", BLOCKING_LOOP_JS);
            var thread = Thread.ofVirtual().start(() -> loop.execute(module));
            return Blocked.start(thread, ready, go);
        }

        @Override
        public void close() {
            context.close();
        }
    }
}
