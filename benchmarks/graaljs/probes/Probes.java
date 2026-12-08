// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import org.graalvm.polyglot.management.ExecutionListener;
import org.graalvm.polyglot.proxy.ProxyExecutable;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Supplier;

/**
 * Phase 2 probes: each answers one question about GraalJS embedding behaviour that the migration assessment depends
 * on, and prints what was observed. Run with run-probes.sh (one JVM, the libraries from syncLibs).
 */
public final class Probes {
    private static Engine engine;

    public static void main(String[] args) throws Exception {
        engine = Engine.newBuilder("js").build();
        System.out.println("engine: " + engine.getImplementationName() + " " + engine.getVersion()
            + ", java " + Runtime.version());
        var probes = new LinkedHashMap<String, Callable<String>>();
        probes.put("multi-thread access while a thread blocks in a host call", Probes::multiThreadBlocked);
        probes.put("context used by two threads one after the other", Probes::migrate);
        probes.put("interrupt() of a busy loop (catchable? context reusable?)", Probes::interruptBusy);
        probes.put("interrupt() while blocked in a host call", Probes::interruptHostBlocked);
        probes.put("close(true) while blocked in a host call", Probes::cancelHostBlocked);
        probes.put("statementLimit + resetLimits", Probes::statementLimit);
        probes.put("sandbox: default globals / Java access", Probes::sandbox);
        probes.put("promise resolved from Java in a later host call", Probes::promiseFromHost);
        probes.put("unhandled rejections option", Probes::unhandledRejections);
        probes.put("modern syntax natively (what Babel lowers today)", Probes::syntax);
        probes.put("200 contexts blocked on virtual threads, 2 carriers", Probes::virtualThreads);
        probes.put("recursion depth, platform vs virtual thread", Probes::recursion);
        probes.put("resource-limit options of the JS language", Probes::limitOptions);
        probes.put("errors thrown by host functions", Probes::hostErrors);
        probes.put("binary data: Java ByteBuffer <-> Uint8Array", Probes::binary);
        probes.put("pause a busy context with an ExecutionListener", Probes::pauseWithListener);
        for (var entry : probes.entrySet()) {
            String result;
            try {
                result = entry.getValue().call();
            } catch (Throwable t) {
                result = "PROBE FAILED: " + t;
            }
            System.out.println("\n## " + entry.getKey() + "\n" + result);
        }
        engine.close();
    }

    private static Context context() {
        return Context.newBuilder("js").engine(engine).allowHostAccess(HostAccess.NONE).build();
    }

    private static String describe(Throwable t) {
        if (t instanceof PolyglotException p) {
            return "PolyglotException(interrupted=" + p.isInterrupted() + ", cancelled=" + p.isCancelled()
                + ", resourceExhausted=" + p.isResourceExhausted() + ", guest=" + p.isGuestException()
                + ", host=" + p.isHostException() + "): " + p.getMessage();
        }
        return t.getClass().getName() + ": " + t.getMessage();
    }

    private static String multiThreadBlocked() throws Exception {
        var ctx = context();
        var inside = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        ctx.getBindings("js").putMember("block", (ProxyExecutable) a -> {
            inside.countDown();
            try { release.await(); } catch (InterruptedException e) { throw new RuntimeException(e); }
            return 1;
        });
        var t = Thread.ofPlatform().start(() -> ctx.eval("js", "block()"));
        inside.await();
        String result;
        try {
            result = "second thread eval returned " + ctx.eval("js", "1 + 1");
        } catch (Throwable e) {
            result = "second thread eval threw " + describe(e);
        }
        release.countDown();
        t.join();
        ctx.close();
        return result;
    }

    private static String migrate() throws Exception {
        var ctx = context();
        var a = new AtomicReference<String>();
        var t1 = Thread.ofPlatform().start(() -> a.set(ctx.eval("js", "globalThis.x = 41; 'set'").asString()));
        t1.join();
        var b = new AtomicReference<String>();
        var t2 = Thread.ofPlatform().start(() -> b.set(ctx.eval("js", "String(x + 1)").asString()));
        t2.join();
        ctx.close();
        return "thread 1: " + a.get() + ", thread 2: " + b.get();
    }

    private static String interruptBusy() throws Exception {
        var ctx = context();
        var error = new AtomicReference<Throwable>();
        var t = Thread.ofPlatform().start(() -> {
            try {
                var r = ctx.eval("js", "globalThis.caught = false; globalThis.fin = false;"
                    + "(function () { try { while (true) {} } catch (e) { caught = String(e); return 'swallowed' } finally { fin = true } })()");
                error.set(new RuntimeException("eval returned normally: " + r));
            } catch (Throwable e) {
                error.set(e);
            }
        });
        Thread.sleep(300);
        long start = System.nanoTime();
        String interrupt;
        try {
            ctx.interrupt(Duration.ofSeconds(5));
            interrupt = "interrupt returned after " + (System.nanoTime() - start) / 1000 + " µs";
        } catch (TimeoutException e) {
            interrupt = "interrupt timed out";
        }
        t.join();
        var after = ctx.eval("js", "JSON.stringify({ caught, fin, next: 1 + 1 })").asString();
        ctx.close();
        return interrupt + "\nthread saw: " + describe(error.get()) + "\nafterwards in the same context: " + after;
    }

    private static String interruptHostBlocked() throws Exception {
        var ctx = context();
        var inside = new CountDownLatch(1);
        var hostInterrupted = new AtomicBoolean();
        ctx.getBindings("js").putMember("block", (ProxyExecutable) a -> {
            inside.countDown();
            try { Thread.sleep(3000); } catch (InterruptedException e) { hostInterrupted.set(true); }
            return 1;
        });
        var t = Thread.ofPlatform().start(() -> { try { ctx.eval("js", "block()"); } catch (Throwable ignored) {} });
        inside.await();
        long start = System.nanoTime();
        String interrupt;
        try {
            ctx.interrupt(Duration.ofMillis(1000));
            interrupt = "interrupt returned after " + (System.nanoTime() - start) / 1_000_000 + " ms";
        } catch (TimeoutException e) {
            interrupt = "interrupt timed out after " + (System.nanoTime() - start) / 1_000_000 + " ms";
        }
        t.join();
        ctx.close();
        return interrupt + "; host Thread.sleep was interrupted: " + hostInterrupted.get();
    }

    private static String cancelHostBlocked() throws Exception {
        var ctx = context();
        var inside = new CountDownLatch(1);
        var hostInterrupted = new AtomicBoolean();
        var error = new AtomicReference<Throwable>();
        ctx.getBindings("js").putMember("block", (ProxyExecutable) a -> {
            inside.countDown();
            try { Thread.sleep(3000); } catch (InterruptedException e) { hostInterrupted.set(true); }
            return 1;
        });
        var t = Thread.ofPlatform().start(() -> {
            try {
                var r = ctx.eval("js", "(function () { try { block(); while (true) {} } catch (e) { return 'swallowed: ' + e } })()");
                error.set(new RuntimeException("eval returned normally: " + r));
            } catch (Throwable e) { error.set(e); }
        });
        inside.await();
        long start = System.nanoTime();
        ctx.close(true);
        long closeMs = (System.nanoTime() - start) / 1_000_000;
        t.join();
        return "close(true) returned after " + closeMs + " ms; host Thread.sleep interrupted: " + hostInterrupted.get()
            + "\nthread saw: " + describe(error.get());
    }

    private static String statementLimit() {
        var out = new StringBuilder();
        var limits = ResourceLimits.newBuilder().statementLimit(1_000_000, null)
            .onLimit(e -> out.append("onLimit called; ")).build();
        var ctx = Context.newBuilder("js").resourceLimits(limits).option("engine.WarnInterpreterOnly", "false").build();
        try {
            var loop = "var n = 0; for (var i = 0; i < 10000; i++) { n++; } n";
            for (int i = 0; i < 3; i++) {
                try {
                    ctx.eval("js", loop);
                    out.append("10k-iteration loop ").append(i).append(": ok; ");
                } catch (PolyglotException e) {
                    out.append("10k-iteration loop ").append(i).append(": ").append(e.getMessage()).append("; ");
                    break;
                }
                if (i == 1) { ctx.resetLimits(); out.append("resetLimits; "); }
            }
            try {
                ctx.eval("js", "try { while (true) {} } catch (e) { 'caught' }");
                out.append("busy loop: no error?!");
            } catch (PolyglotException e) {
                out.append("busy loop: ").append(describe(e)).append("; ");
            }
            try {
                ctx.eval("js", "1");
                out.append("context still usable");
            } catch (Throwable e) {
                out.append("context afterwards: ").append(describe(e));
            }
        } finally {
            try { ctx.close(); out.append("; close() ok"); } catch (Throwable e) { out.append("; close() threw ").append(describe(e)); }
        }
        return out.toString();
    }

    private static String sandbox() {
        var script = "Object.getOwnPropertyNames(globalThis).filter(n => !/^[A-Z]/.test(n) || "
            + "['Java','Polyglot','Graal','Packages','Intl','WebAssembly','SharedArrayBuffer','Atomics'].includes(n)).sort().join(' ')";
        var out = new StringBuilder();
        try (var ctx = context()) {
            out.append("HostAccess.NONE, defaults: ").append(ctx.eval("js", script).asString()).append('\n');
            out.append("typeof Java.type: ").append(ctx.eval("js", "typeof Java === 'object' ? typeof Java.type : 'no Java'").asString()).append('\n');
            try {
                ctx.eval("js", "Java.type('java.lang.System')");
                out.append("Java.type('java.lang.System') worked!\n");
            } catch (PolyglotException e) {
                out.append("Java.type('java.lang.System'): ").append(e.getMessage()).append('\n');
            }
        }
        try (var ctx = Context.newBuilder("js").engine(engine).allowHostAccess(HostAccess.NONE)
            .option("js.print", "false").option("js.load", "false").option("js.console", "false")
            .option("js.graal-builtin", "false").option("js.polyglot-builtin", "false")
            .option("js.java-package-globals", "false").allowExperimentalOptions(true).build()) {
            out.append("with print/load/console/graal/polyglot/java-package-globals off: ").append(ctx.eval("js", script).asString());
        } catch (Throwable e) {
            out.append("restricted context failed: ").append(describe(e));
        }
        return out.toString();
    }

    private static String promiseFromHost() {
        var log = new ArrayList<String>();
        try (var ctx = context()) {
            ctx.getBindings("js").putMember("log", (ProxyExecutable) a -> { log.add(a[0].asString()); return null; });
            ctx.eval("js", "globalThis.p = new Promise(r => { globalThis.resolve = r });"
                + "(async () => { log('before await'); const v = await p; log('after await: ' + v) })(); log('eval returns')");
            log.add("host: eval returned");
            ctx.getBindings("js").getMember("resolve").execute(42);
            log.add("host: resolve() returned");
            ctx.eval("js", "log('next eval')");
        }
        return String.join(" | ", log);
    }

    private static String unhandledRejections() {
        var out = new StringBuilder();
        for (var mode : new String[]{ "none", "warn", "throw" }) {
            try (var ctx = Context.newBuilder("js").engine(engine).allowHostAccess(HostAccess.NONE)
                .option("js.unhandled-rejections", mode).build()) {
                ctx.eval("js", "Promise.reject(new Error('boom')); 1");
                out.append(mode).append(": eval returned normally; ");
            } catch (Throwable e) {
                out.append(mode).append(": ").append(describe(e)).append("; ");
            }
        }
        return out.toString();
    }

    private static String syntax() {
        var snippets = new LinkedHashMap<String, String>();
        snippets.put("async/await", "(async () => { await null; return 1 })() instanceof Promise");
        snippets.put("async generator + for await", "(async () => { async function* g() { yield 1 } for await (const x of g()) {} })(), true");
        snippets.put("class fields/#private/static block", "class A { #x = 1; static y; static { A.y = 2 } get x() { return this.#x } }; new A().x === 1 && A.y === 2");
        snippets.put("class extends Error/Map", "class E extends Error {}; class M extends Map {}; new E() instanceof Error && new M() instanceof Map");
        snippets.put("let in loop closures", "var fs = []; for (let i = 0; i < 2; i++) fs.push(() => i); fs[0]() === 0");
        snippets.put("spread/destructuring/new.target", "function F() { return new.target === F }; var [a, ...b] = [1, 2, 3]; Math.max(...b) === 3 && new F() instanceof Object");
        snippets.put("ES modules (as module source)", null);
        snippets.put("Iterator helpers", "[1,2,3].values().map(x => x * 2).toArray().join() === '2,4,6'");
        snippets.put("Uint8Array.fromBase64", "typeof Uint8Array.fromBase64 === 'function'");
        snippets.put("using declarations", "{ using x = { [Symbol.dispose]() {} } } true");
        snippets.put("decorators", "function d(v) { return v } class C { @d m() {} } true");
        var out = new StringBuilder();
        try (var ctx = context()) {
            for (var e : snippets.entrySet()) {
                String r;
                try {
                    if (e.getValue() == null) {
                        var src = Source.newBuilder("js", "export const v = 1; globalThis.esm = v;", "m.mjs").buildLiteral();
                        ctx.eval(src);
                        r = String.valueOf(ctx.eval("js", "globalThis.esm === 1").asBoolean());
                    } else {
                        r = ctx.eval("js", e.getValue()).toString();
                    }
                } catch (PolyglotException ex) {
                    r = "ERROR " + ex.getMessage();
                }
                out.append(e.getKey()).append(": ").append(r).append('\n');
            }
        }
        return out.toString().trim();
    }

    private static String virtualThreads() throws Exception {
        int n = 200;
        var blocked = new CountDownLatch(n);
        var release = new CountDownLatch(1);
        var carriers = ConcurrentHashMap.<String>newKeySet();
        var errors = new AtomicInteger();
        var contexts = new ArrayList<Context>();
        for (int i = 0; i < n; i++) {
            var ctx = context();
            ctx.getBindings("js").putMember("block", (ProxyExecutable) a -> {
                var name = Thread.currentThread().toString();
                var at = name.indexOf('@');
                carriers.add(at >= 0 ? name.substring(at) : name);
                blocked.countDown();
                try { release.await(); } catch (InterruptedException e) { throw new RuntimeException(e); }
                return 1;
            });
            contexts.add(ctx);
        }
        long start = System.nanoTime();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (var ctx : contexts) {
                executor.submit(() -> {
                    try { ctx.eval("js", "var s = 0; for (var i = 0; i < 1000; i++) s += i; block(); s"); }
                    catch (Throwable e) { errors.incrementAndGet(); }
                });
            }
            var all = blocked.await(60, TimeUnit.SECONDS);
            var ms = (System.nanoTime() - start) / 1_000_000;
            release.countDown();
            executor.shutdown();
            executor.awaitTermination(60, TimeUnit.SECONDS);
            for (var ctx : contexts) ctx.close();
            return "all " + n + " blocked at once: " + all + " (" + (n - blocked.getCount()) + " reached the host call, "
                + ms + " ms); distinct carriers seen: " + carriers + "; errors: " + errors.get()
                + "; parallelism=" + System.getProperty("jdk.virtualThreadScheduler.parallelism");
        }
    }

    private static String recursion() throws Exception {
        Supplier<String> probe = () -> {
            try (var ctx = context()) {
                return ctx.eval("js", "var d = 0; function f() { d++; f() } "
                    + "try { f(); 'no error' } catch (e) { e.constructor.name + ': ' + e.message + ' at depth ' + d }").asString();
            }
        };
        var platform = new AtomicReference<String>();
        Thread.ofPlatform().start(() -> platform.set(probe.get())).join();
        var big = new AtomicReference<String>();
        Thread.ofPlatform().stackSize(16L << 20).start(() -> big.set(probe.get())).join();
        var virtual = new AtomicReference<String>();
        Thread.ofVirtual().start(() -> virtual.set(probe.get())).join();
        return "platform thread (default stack): " + platform.get() + "\nplatform thread (16 MiB stack): " + big.get()
            + "\nvirtual thread: " + virtual.get();
    }

    private static String limitOptions() {
        var out = new StringBuilder();
        for (var d : engine.getLanguages().get("js").getOptions()) {
            var name = d.getName();
            if (name.contains("limit") || name.contains("length") || name.contains("max") || name.contains("stack")
                || name.contains("timer") || name.contains("rejection") || name.contains("unsafe")) {
                out.append(name).append(" [").append(d.getStability()).append("]: ").append(d.getHelp()).append('\n');
            }
        }
        try {
            Context.newBuilder("js").option("sandbox.MaxHeapMemory", "64MB").build().close();
            out.append("sandbox.MaxHeapMemory: accepted");
        } catch (Throwable e) {
            out.append("sandbox.MaxHeapMemory: ").append(describe(e));
        }
        return out.toString().trim();
    }

    private static String hostErrors() {
        var out = new StringBuilder();
        try (var ctx = context()) {
            var errorCtor = ctx.eval("js", "Error");
            ctx.getBindings("js").putMember("failJava", (ProxyExecutable) a -> { throw new IllegalStateException("java message"); });
            ctx.getBindings("js").putMember("failGuest", (ProxyExecutable) a -> {
                var err = errorCtor.newInstance("guest message");
                err.putMember("code", "ENOENT");
                throw err.throwException();
            });
            out.append("host RuntimeException: ").append(ctx.eval("js",
                "try { failJava(); 'not thrown' } catch (e) { 'caught, instanceof Error=' + (e instanceof Error) + ', message=' + e.message + ', typeof=' + typeof e }").asString()).append('\n');
            out.append("Value.throwException(): ").append(ctx.eval("js",
                "try { failGuest(); 'not thrown' } catch (e) { 'caught, instanceof Error=' + (e instanceof Error) + ', message=' + e.message + ', code=' + e.code }").asString());
        }
        return out.toString();
    }

    private static String binary() {
        var access = HostAccess.newBuilder(HostAccess.NONE).allowBufferAccess(true).build();
        try (var ctx = Context.newBuilder("js").allowHostAccess(access).option("engine.WarnInterpreterOnly", "false").build()) {
            var bytes = new byte[]{ 1, 2, 3, (byte) 255 };
            ctx.getBindings("js").putMember("buf", java.nio.ByteBuffer.wrap(bytes));
            var out = new StringBuilder();
            out.append("JS view of a host ByteBuffer: ").append(ctx.eval("js",
                "try { var u = new Uint8Array(buf); u[0] = 9; 'Uint8Array(' + u.length + ') ' + Array.from(u).join() } catch (e) { 'ERROR ' + e }").asString());
            out.append("; host array after JS write: ").append(Arrays.toString(bytes));
            var u8 = ctx.eval("js", "new Uint8Array([5, 6, 7])");
            out.append("\nhost view of a Uint8Array: hasBufferElements=").append(u8.hasBufferElements())
                .append(", hasArrayElements=").append(u8.hasArrayElements());
            var ab = ctx.eval("js", "new Uint8Array([5, 6, 7]).buffer");
            if (ab.hasBufferElements()) {
                var copy = new byte[(int) ab.getBufferSize()];
                ab.readBuffer(0, copy, 0, copy.length);
                out.append("; ArrayBuffer.readBuffer -> ").append(Arrays.toString(copy));
            }
            return out.toString();
        }
    }

    private static String pauseWithListener() throws Exception {
        var ctx = context();
        var paused = new AtomicBoolean();
        var parkedOnce = new CountDownLatch(1);
        var gate = new Semaphore(0);
        var counter = new AtomicLong();
        var worker = new AtomicReference<Thread>();
        var listener = ExecutionListener.newBuilder().statements(true).onEnter(ev -> {
            counter.incrementAndGet();
            if (paused.get() && Thread.currentThread() == worker.get()) {
                parkedOnce.countDown();
                gate.acquireUninterruptibly();
            }
        }).attach(engine);
        var t = Thread.ofPlatform().unstarted(() -> {
            try { ctx.eval("js", "var n = 0; while (true) { n++ }"); } catch (Throwable ignored) {}
        });
        worker.set(t);
        t.start();
        Thread.sleep(200);
        paused.set(true);
        var stopped = parkedOnce.await(2, TimeUnit.SECONDS);
        long before = counter.get();
        Thread.sleep(300);
        long during = counter.get() - before;
        paused.set(false);
        gate.release();
        Thread.sleep(200);
        long after = counter.get();
        listener.close();
        ctx.close(true);
        t.join();
        return "paused at a statement: " + stopped + "; statements while paused: " + during
            + "; statements after continue: " + (after - before - during);
    }
}
