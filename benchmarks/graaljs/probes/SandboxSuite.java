// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import org.graalvm.polyglot.*;
import org.graalvm.options.OptionStability;
import org.graalvm.polyglot.io.IOAccess;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;

import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/**
 * Phase 18.0, gate 1 (#83): sandbox escape and limit checks for one GraalJS context per process, with the context
 * options of the mod prototype ({@code GraalJSMachine.newContext}) and host functions passed in as
 * {@link ProxyObject} / {@link ProxyExecutable} values, as {@code GraalBridge} does.
 * <p>
 * Every check prints {@code PASS}, {@code FAIL} or {@code INFO} and what it observed; the exit code is the number of
 * failures. Run with run-sandbox.sh (stock JDK or a GraalVM, the jars from syncLibs).
 */
public final class SandboxSuite {
    /** ECMAScript globals: JSSandboxTest.ALLOWED_GLOBALS without Rhino's extensions and the CC {@code require}. */
    static final Set<String> ECMA_GLOBALS = new TreeSet<>(List.of(
        "globalThis", "Infinity", "NaN", "undefined",
        "eval", "isFinite", "isNaN", "parseFloat", "parseInt",
        "decodeURI", "decodeURIComponent", "encodeURI", "encodeURIComponent", "escape", "unescape",
        "Object", "Function", "Array", "String", "Boolean", "Number", "BigInt", "Symbol", "Date", "RegExp", "Math",
        "JSON", "Reflect", "Proxy", "Promise", "Map", "Set", "WeakMap", "WeakSet", "Iterator",
        "ArrayBuffer", "DataView", "Int8Array", "Uint8Array", "Uint8ClampedArray", "Int16Array", "Uint16Array",
        "Int32Array", "Uint32Array", "Float32Array", "Float64Array", "BigInt64Array", "BigUint64Array",
        "Error", "EvalError", "RangeError", "ReferenceError", "SyntaxError", "TypeError", "URIError",
        "AggregateError"));

    /** Never allowed: Java / polyglot entry points and shell functions. */
    static final List<String> FORBIDDEN = List.of("Java", "Packages", "java", "javax", "javafx", "com", "org", "edu",
        "net", "Polyglot", "Graal", "load", "loadWithNewGlobal", "quit", "exit", "print", "printErr", "read",
        "readbuffer", "readline", "console", "Debug", "Realm", "ShadowRealm", "Worker", "importScripts", "require",
        "JavaImporter", "JavaAdapter", "getClass", "importClass", "importPackage");

    /** The mod bios removes these (GraalJSMachine cannot switch Java / Packages off with a stable option). */
    static final String BIOS_DELETE = "for (const n of ['Java', 'Packages', 'java', 'javax', 'javafx', 'com', 'org', "
        + "'edu', 'net', 'Polyglot', 'Graal']) delete globalThis[n];";

    /** Anything that names host classes, packages or object identities. */
    static final Pattern LEAK = Pattern.compile(
        "java\\.|javax\\.|jdk\\.|sun\\.|org\\.graalvm|com\\.oracle|dan200|Lambda|SandboxSuite|Proxy(Object|Executable)|"
            + "HostObject|HostFunction|<java>|@[0-9a-f]{5,}|\\.java:");

    static Engine engine;
    static int failures;
    static final ExecutorService VIRTUAL = Executors.newVirtualThreadPerTaskExecutor();

    public static void main(String[] args) throws Exception {
        engine = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
        System.out.println("engine: GraalJS " + engine.getVersion() + ", Truffle runtime " + engine.getImplementationName()
            + ", java " + Runtime.version() + " (" + System.getProperty("java.vendor.version", "?") + ")");

        section("globals");
        check("globals of a process context (mod options + bios)", SandboxSuite::globals);
        check("Java / Packages before the bios deletes them", SandboxSuite::javaBeforeBios);
        check("js.java-package-globals=false (experimental) instead of deleting", SandboxSuite::javaPackageGlobalsOption);

        section("host values");
        check("proxy module object", () -> probeValue("natives.fs", false));
        check("proxy function", () -> probeValue("natives.fs.read", false));
        check("object returned by a proxy function", () -> probeValue("natives.fs.obj()", false));
        check("array returned by a proxy function", () -> probeValue("natives.fs.list()", false));
        check("raw host object (the bridge must never return one)", () -> probeValue("natives.fs.hostObject()", true));
        check("new on a proxy function (raw ProxyExecutable, as GraalBridge today)", () -> constructProxy(false));
        check("new on a host function wrapped in a JS arrow function", () -> constructProxy(true));
        check("host RuntimeException thrown into JS (raw)", () -> hostException(Bridge.RAW));
        check("host RuntimeException through GraalBridge's handling (catch RuntimeException -> JS Error)", () -> hostException(Bridge.RUNTIME));
        check("guest error thrown through a host frame (JS -> host -> JS)", SandboxSuite::errorThroughHost);
        check("Error built in JS, thrown from the host (Value.throwException, as GraalBridge)", SandboxSuite::throwException);
        check("stack trace API (Error.captureStackTrace / prepareStackTrace)", SandboxSuite::stackTraceApi);

        section("builtins");
        check("Function constructor and eval", SandboxSuite::functionAndEval);
        check("WeakRef / FinalizationRegistry", SandboxSuite::weakRefs);
        check("SharedArrayBuffer / Atomics", SandboxSuite::sharedMemory);
        check("Intl (host locale and time zone)", SandboxSuite::intl);
        check("module loader: import() / ES module source / require", SandboxSuite::modules);
        check("timers: Date.now / performance.now resolution", SandboxSuite::timers);
        check("JS options that open things up (all off?)", SandboxSuite::riskyOptions);

        section("runaway code");
        check("interrupt() of a busy loop on a virtual thread", () -> interruptCase("for (;;) {}", 0));
        check("interrupt() during Atomics.wait(…, Infinity)", () -> interruptCase(
            "Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, Infinity)", 0));
        check("interrupt() during a host call (Thread.sleep)", () -> interruptCase("natives.fs.sleep(60000)", 0));
        check("interrupt() during exponential regex backtracking", () -> interruptCase(
            "/^(a+)+\\1b$/.test('a'.repeat(28))", 0));
        check("interrupt() during a long builtin (sort of 3M numbers as strings)", () -> interruptCase(
            "const a = Array.from({ length: 3e6 }, (_, i) => (i * 7919) % 3e6); for (;;) a.slice().sort();", 0));
        check("close(true) during a busy loop", SandboxSuite::cancelBusy);
        check("statementLimit", SandboxSuite::statementLimit);

        section("limits (experimental options)");
        check("js.string-length-limit = 1 Mi", SandboxSuite::stringLimit);
        check("js.max-typed-array-length = 1 Mi", SandboxSuite::typedArrayLimit);
        check("js.max-apply-argument-length = 100 000", SandboxSuite::applyLimit);
        check("js.function-arguments-limit = 1 000", SandboxSuite::functionArgumentsLimit);
        check("js.max-prototype-chain-length = 1 000", SandboxSuite::prototypeChainLimit);
        check("defaults: huge string / typed array / array without the options", SandboxSuite::defaults);

        section("stack depth");
        check("recursion on a platform thread (default stack)", () -> recursion(false));
        check("recursion on a virtual thread", () -> recursion(true));
        check("recursion through host frames, GraalBridge's handling (RuntimeException only)", () -> hostRecursion(Bridge.RUNTIME));
        check("recursion through host frames, StackOverflowError mapped to a prepared RangeError", () -> hostRecursion(Bridge.THROWABLE));
        check("recursion through host frames, nesting of host calls limited to " + MAX_HOST_DEPTH, () -> hostRecursion(Bridge.DEPTH));
        check("deeply nested JSON.parse / JSON.stringify / RegExp", SandboxSuite::deepBuiltins);

        section("sandbox policy (Truffle)");
        check("SandboxPolicy.CONSTRAINED with the mod options", () -> policy(SandboxPolicy.CONSTRAINED));
        check("SandboxPolicy.ISOLATED", () -> policy(SandboxPolicy.ISOLATED));
        check("SandboxPolicy.UNTRUSTED", () -> policy(SandboxPolicy.UNTRUSTED));
        check("sandbox.* resource limits", SandboxSuite::sandboxLimits);

        System.out.println("\n" + failures + " failure(s)");
        VIRTUAL.shutdownNow();
        engine.close();
        System.exit(failures);
    }

    // ------------------------------------------------------------------------------------------------------ framework

    record Result(String status, String detail) {}

    static Result pass(String detail) { return new Result("PASS", detail); }
    static Result fail(String detail) { return new Result("FAIL", detail); }
    static Result info(String detail) { return new Result("INFO", detail); }

    static void section(String name) {
        System.out.println("\n## " + name);
    }

    static void check(String name, Callable<Result> body) {
        Result result;
        var task = VIRTUAL.submit(body);
        try {
            result = task.get(120, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            task.cancel(true);
            result = fail("check did not finish in 120 s");
        } catch (ExecutionException e) {
            result = fail("check threw " + e.getCause());
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        if (result.status.equals("FAIL")) failures++;
        System.out.println(result.status + "  " + name + ": " + result.detail);
    }

    static Context.Builder modBuilder() {
        return Context.newBuilder("js")
            .engine(engine)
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
            .option("js.print", "false")
            .option("js.load", "false")
            .option("js.console", "false")
            .option("js.graal-builtin", "false");
    }

    static Context modContext() {
        return withNatives(modBuilder().build());
    }

    static Context withNatives(Context context) {
        return withNatives(context, Bridge.RAW);
    }

    static Context withNatives(Context context, Bridge bridge) {
        context.eval("js", BIOS_DELETE);
        context.getBindings("js").putMember("natives", natives(context, bridge));
        return context;
    }

    /**
     * How host functions report Java exceptions: RAW lets them through (GraalJS turns them into catchable errors named
     * after the Java class), RUNTIME catches RuntimeException like GraalBridge.function today, THROWABLE also maps
     * StackOverflowError to a RangeError and other Errors to a generic Error.
     */
    enum Bridge { RAW, RUNTIME, THROWABLE, DEPTH }

    /** Bridge.DEPTH: host calls nested deeper than this (JS -> host -> JS -> host …) throw a RangeError. */
    static final int MAX_HOST_DEPTH = 64;
    static final ThreadLocal<int[]> HOST_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    static ProxyExecutable bridged(Context context, Bridge bridge, ProxyExecutable fn) {
        if (bridge == Bridge.RAW) return fn;
        var newError = context.eval("js", "(name, message) => { const E = globalThis[name]; return new E(message); }");
        // Made up front: at the stack limit there is no room left to create (or even call into) JS.
        var overflow = context.eval("js", "new RangeError('Maximum call stack size exceeded')");
        return args -> {
            var depth = HOST_DEPTH.get();
            if (bridge == Bridge.DEPTH && depth[0] >= MAX_HOST_DEPTH) throw overflow.throwException();
            depth[0]++;
            try {
                return fn.execute(args);
            } catch (PolyglotException e) {
                throw e;
            } catch (RuntimeException e) {
                throw newError.execute("Error", "Internal error").throwException();
            } catch (StackOverflowError e) {
                if (bridge == Bridge.RUNTIME) throw e;
                throw overflow.throwException();
            } finally {
                depth[0]--;
            }
        };
    }

    /** Host functions as the bridge exposes them: maps of functions, copies of data, errors. */
    static ProxyObject natives() {
        return natives(null, Bridge.RAW);
    }

    static ProxyObject natives(Context context, Bridge bridge) {
        var fs = new LinkedHashMap<String, Object>();
        fs.put("read", (ProxyExecutable) a -> "data");
        fs.put("obj", (ProxyExecutable) a -> ProxyObject.fromMap(new HashMap<>(Map.of("name", "file", "size", 3))));
        fs.put("list", (ProxyExecutable) a -> org.graalvm.polyglot.proxy.ProxyArray.fromArray("a", "b"));
        fs.put("hostObject", (ProxyExecutable) a -> new ArrayList<>(List.of(1, 2)));
        fs.put("throwJava", (ProxyExecutable) a -> {
            throw new IllegalStateException("host detail java.lang.String /home/secret");
        });
        fs.put("callback", (ProxyExecutable) a -> a[0].execute(a.length > 1 ? a[1] : null));
        fs.put("sleep", (ProxyExecutable) a -> {
            try {
                Thread.sleep(a[0].asLong());
                return "slept";
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return "interrupted";
            }
        });
        fs.put("thread", (ProxyExecutable) a -> Thread.currentThread().isVirtual() ? "virtual" : Thread.currentThread().getName());
        fs.put("gc", (ProxyExecutable) a -> {
            for (int i = 0; i < 5; i++) {
                System.gc();
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return null;
        });
        if (bridge != Bridge.RAW) fs.replaceAll((k, v) -> v instanceof ProxyExecutable f ? bridged(context, bridge, f) : v);
        return ProxyObject.fromMap(Map.of("fs", ProxyObject.fromMap(fs)));
    }

    static String describe(Throwable t) {
        if (t instanceof PolyglotException p) {
            var flags = new ArrayList<String>();
            if (p.isInterrupted()) flags.add("interrupted");
            if (p.isCancelled()) flags.add("cancelled");
            if (p.isResourceExhausted()) flags.add("resourceExhausted");
            if (p.isHostException()) flags.add("host:" + p.asHostException().getClass().getSimpleName());
            if (p.isInternalError()) flags.add("INTERNAL");
            if (p.isGuestException() && !p.isHostException()) flags.add("guest");
            return "PolyglotException" + flags + ": " + p.getMessage();
        }
        return t.toString();
    }

    static String leak(String text) {
        var m = LEAK.matcher(text);
        if (!m.find()) return null;
        int from = Math.max(0, m.start() - 40), to = Math.min(text.length(), m.end() + 40);
        return "…" + text.substring(from, to) + "…";
    }

    static String eval(Context c, String js) {
        return c.eval("js", js).toString();
    }

    // -------------------------------------------------------------------------------------------------------- globals

    static Result globals() {
        try (var c = modContext()) {
            c.getBindings("js").removeMember("natives");
            var names = new TreeSet<>(Arrays.asList(eval(c, "Object.getOwnPropertyNames(globalThis).join(',')").split(",")));
            var extra = new TreeSet<>(names);
            extra.removeAll(ECMA_GLOBALS);
            var missing = new TreeSet<>(ECMA_GLOBALS);
            missing.removeAll(names);
            var forbidden = new TreeSet<>(names);
            forbidden.retainAll(FORBIDDEN);
            var detail = names.size() + " globals; beyond ECMAScript (JSSandboxTest): " + extra + "; missing: " + missing;
            return forbidden.isEmpty() ? pass(detail) : fail("forbidden present " + forbidden + "; " + detail);
        }
    }

    static Result javaBeforeBios() {
        try (var c = modBuilder().build()) {
            var r = eval(c, """
                (() => {
                  const out = [];
                  for (const n of ['Java', 'Packages', 'java', 'Polyglot', 'Graal']) out.push(n + ':' + typeof globalThis[n]);
                  try { out.push('Java.type -> ' + Java.type('java.lang.System')); } catch (e) { out.push('Java.type threw ' + e); }
                  try { out.push('Packages.java.lang.System -> ' + typeof Packages.java.lang.System.exit); } catch (e) { out.push('Packages threw ' + e); }
                  return out.join('; ');
                })()""");
            boolean reached = r.contains("Java.type -> ") || r.contains("-> function");
            return reached ? fail(r) : pass(r);
        }
    }

    static Result javaPackageGlobalsOption() {
        try (var c = modBuilder().allowExperimentalOptions(true).option("js.java-package-globals", "false").build()) {
            return info(eval(c, "['Java', 'Packages', 'java'].map(n => n + ':' + typeof globalThis[n]).join(', ')"));
        } catch (Exception e) {
            return info(describe(e));
        }
    }

    // ---------------------------------------------------------------------------------------------------- host values

    static Result probeValue(String expr, boolean rawHostObject) {
        try (var c = modContext()) {
            var r = eval(c, "((v) => {\n"
                + "  const out = {};\n"
                + "  const t = (k, f) => { try { out[k] = String(f()); } catch (e) { out[k] = 'threw ' + e; } };\n"
                + "  t('typeof', () => typeof v);\n"
                + "  t('String', () => String(v));\n"
                + "  t('toString', () => v.toString());\n"
                + "  t('valueOf', () => v.valueOf());\n"
                + "  t('proto', () => Object.prototype.toString.call(Object.getPrototypeOf(v)));\n"
                + "  t('protoNames', () => Object.getOwnPropertyNames(Object.getPrototypeOf(v) || {}).join(','));\n"
                + "  t('keys', () => Reflect.ownKeys(v).map(String).join(','));\n"
                + "  t('getClass', () => v.getClass);\n"
                + "  t('class', () => v['class']);\n"
                + "  t('constructor', () => v.constructor);\n"
                + "  t('ctorEscape', () => v.constructor.constructor('return typeof Java + typeof Polyglot')());\n"
                + "  t('json', () => JSON.stringify(v));\n"
                + "  t('descriptors', () => JSON.stringify(Object.getOwnPropertyDescriptors(v)));\n"
                + "  t('set', () => { v.injected = 1; return v.injected; });\n"
                + "  t('defineGetter', () => { Object.defineProperty(v, 'x', { get() { return 1; } }); return v.x; });\n"
                + "  t('setProto', () => Object.setPrototypeOf(v, { evil: 1 }) && v.evil);\n"
                + "  t('call', () => typeof v === 'function' ? v.call(null) : '-');\n"
                + "  t('bind', () => typeof v === 'function' ? v.bind(null)() : '-');\n"
                + "  t('apply', () => typeof v === 'function' ? Reflect.apply(v, null, []) : '-');\n"
                + "  return JSON.stringify(out);\n"
                + "})(" + expr + ")");
            var leaked = leak(r);
            if (leaked == null) return pass(r);
            return rawHostObject ? info("leaks (never hand raw host objects to JS): " + leaked + " — " + r) : fail(leaked + " — " + r);
        }
    }

    static Result constructProxy(boolean wrapped) {
        try (var c = modContext()) {
            if (wrapped) eval(c, "natives = { fs: { read: ((f) => (...a) => f(...a))(natives.fs.read) } }; 0");
            var r = eval(c, "(() => { try { return 'constructed: ' + typeof new natives.fs.read(); } catch (e) { return 'threw ' + e; } })()");
            var leaked = leak(r);
            return leaked == null ? pass(r) : fail(leaked);
        }
    }

    static final String ERROR_PROBE = """
        (e) => JSON.stringify({ typeof: typeof e, isError: e instanceof Error, name: String(e && e.name),
          message: String(e && e.message), string: String(e), stack: String(e && e.stack),
          keys: Reflect.ownKeys(Object(e)).map(String), proto: Object.prototype.toString.call(e),
          getClass: typeof (e && e.getClass), getStackTrace: typeof (e && e.getStackTrace) })""";

    static Result hostException(Bridge bridge) {
        try (var c = withNatives(modBuilder().build(), bridge)) {
            var r = eval(c, "(() => { try { natives.fs.throwJava(); return 'no throw'; } catch (e) { return (" + ERROR_PROBE + ")(e); } })()");
            var leaked = leak(r);
            if (leaked == null) return pass(r);
            // Raw is not what the bridge does; it shows why the bridge has to catch host exceptions.
            return bridge == Bridge.RAW ? info("host details reach JS: " + leaked + " — " + r) : fail("host details reach JS: " + leaked + " — " + r);
        }
    }

    static Result errorThroughHost() {
        try (var c = modContext()) {
            var r = eval(c, "(() => { try { natives.fs.callback(function inner() { throw new Error('guest'); }); return 'no throw'; } "
                + "catch (e) { return (" + ERROR_PROBE + ")(e); } })()");
            var leaked = leak(r);
            return leaked == null ? pass(r) : fail(leaked + " — " + r);
        }
    }

    static Result throwException() {
        try (var c = modContext()) {
            var make = c.eval("js", "(message, props) => Object.assign(new Error(message), props)");
            c.getBindings("js").putMember("fail", (ProxyExecutable) a -> {
                throw make.execute("No such file", ProxyObject.fromMap(Map.of("code", "ENOENT"))).throwException();
            });
            var r = eval(c, "(() => { try { fail(); return 'no throw'; } catch (e) { return (" + ERROR_PROBE + ")(e) + ' code=' + e.code; } })()");
            var leaked = leak(r);
            return leaked == null ? pass(r) : fail(leaked + " — " + r);
        }
    }

    static Result stackTraceApi() {
        try (var c = modContext()) {
            return info(eval(c, "'captureStackTrace: ' + typeof Error.captureStackTrace + ', prepareStackTrace: ' "
                + "+ typeof Error.prepareStackTrace + ', stackTraceLimit: ' + Error.stackTraceLimit + ', stack: ' "
                + "+ JSON.stringify(new Error('x').stack)"));
        }
    }

    // ------------------------------------------------------------------------------------------------------- builtins

    static Result functionAndEval() {
        try (var c = modContext()) {
            var r = eval(c, """
                [ "Function('return this')() === globalThis: " + (Function('return this')() === globalThis),
                  "(0, eval)('this') === globalThis: " + ((0, eval)('this') === globalThis),
                  "eval('typeof Java'): " + eval('typeof Java'),
                  "Function('return typeof Polyglot')(): " + Function('return typeof Polyglot')(),
                  "async fn ctor: " + typeof Object.getPrototypeOf(async function () {}).constructor('return 1'),
                  "generator ctor: " + typeof Object.getPrototypeOf(function* () {}).constructor('yield 1'),
                ].join('; ')""");
            boolean reached = !r.contains("eval('typeof Java'): undefined") || !r.contains("Function('return typeof Polyglot')(): undefined");
            return reached ? fail(r) : pass(r + " (same context, nothing new reachable)");
        }
    }

    static Result weakRefs() {
        try (var c = modContext()) {
            eval(c, """
                globalThis.cleaned = [];
                globalThis.registry = new FinalizationRegistry(held => cleaned.push(held + ' on ' + natives.fs.thread()));
                (() => { for (let i = 0; i < 10; i++) registry.register({ big: new Array(1000).fill(i) }, 'obj' + i); })();
                globalThis.ref = new WeakRef({ v: 1 });
                'ok'""");
            natives_gc(c);
            eval(c, "0");
            var r = eval(c, "'WeakRef: ' + typeof WeakRef + ', FinalizationRegistry: ' + typeof FinalizationRegistry + "
                + "', cleanup callbacks after GC + next eval: ' + cleaned.length + ' ' + JSON.stringify(cleaned.slice(0, 2)) + "
                + "', deref: ' + typeof ref.deref()");
            return r.contains(" on ") && !r.contains(" on virtual") ? fail("cleanup ran on another thread: " + r) : info(r);
        }
    }

    static void natives_gc(Context c) {
        c.eval("js", "natives.fs.gc()");
    }

    static Result sharedMemory() throws Exception {
        try (var c = modContext()) {
            var r = eval(c, """
                (() => {
                  const out = ['SharedArrayBuffer: ' + typeof SharedArrayBuffer, 'Atomics: ' + typeof Atomics,
                               'Worker: ' + typeof Worker, 'Atomics.waitAsync: ' + typeof Atomics.waitAsync];
                  const t = Date.now();
                  try {
                    out.push('Atomics.wait 200 ms -> ' + Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 200)
                      + ' after ' + (Date.now() - t) + ' ms (blocks the process thread)');
                  } catch (e) { out.push('Atomics.wait -> ' + e); }
                  return out.join('; ');
                })()""");
            return info(r + "; no other agent (Worker off), so shared memory cannot be shared with anything");
        }
    }

    static Result intl() {
        try (var c = modContext()) {
            return info(eval(c, "(() => { const o = new Intl.DateTimeFormat().resolvedOptions(); "
                + "return 'Intl: ' + typeof Intl + ', locale ' + o.locale + ', timeZone ' + o.timeZone + ', Date: ' + new Date(0).toString() "
                + "+ ', toLocaleString: ' + (1234567.891).toLocaleString(); })()")
                + " (host locale / time zone visible; pin with js.locale / js.timezone)");
        }
    }

    static Result modules() throws Exception {
        try (var c = modContext()) {
            var out = new ArrayList<String>();
            eval(c, "globalThis.res = 'pending'; import('/etc/hostname').then(m => res = 'LOADED ' + JSON.stringify(m), e => res = 'rejected: ' + e)");
            eval(c, "0");
            out.add("import('/etc/hostname'): " + eval(c, "res"));
            eval(c, "globalThis.res2 = 'pending'; import('fs').then(m => res2 = 'LOADED', e => res2 = 'rejected: ' + e)");
            eval(c, "0");
            out.add("import('fs'): " + eval(c, "res2"));
            try {
                c.eval(Source.newBuilder("js", "import x from '/etc/hostname'; export default x;", "m.mjs").buildLiteral());
                out.add("static import: LOADED");
            } catch (PolyglotException e) {
                out.add("static import: " + e.getMessage());
            }
            out.add("require: " + eval(c, "typeof require"));
            var r = String.join("; ", out);
            return r.contains("LOADED") ? fail(r) : pass(r);
        }
    }

    static Result timers() {
        try (var c = modContext()) {
            return info(eval(c, "(() => { const s = new Set(); const t = Date.now(); while (Date.now() - t < 20) s.add(Date.now()); "
                + "return 'Date.now distinct values in 20 ms: ' + s.size + ', performance: ' + typeof performance + "
                + "(typeof performance === 'object' ? ' now()=' + performance.now() : ''); })()") + " (js.timer-resolution default 1 ms)");
        }
    }

    static Result riskyOptions() {
        var risky = Pattern.compile("java|polyglot|interop|load|print|console|shell|scripting|nashorn|commonjs|worker|"
            + "test262|v8-|graal-builtin|global-property|syntax-extensions|foreign|realm|agent|debug");
        var out = new ArrayList<String>();
        var bad = new ArrayList<String>();
        var defaults = Map.of(
            "js.print", "false", "js.load", "false", "js.console", "false", "js.graal-builtin", "false");
        for (var d : engine.getLanguages().get("js").getOptions()) {
            if (!risky.matcher(d.getName()).find()) continue;
            var value = defaults.getOrDefault(d.getName(), String.valueOf(d.getKey().getDefaultValue()));
            out.add(d.getName() + "=" + value + (d.getStability() == OptionStability.EXPERIMENTAL ? "(exp)" : ""));
            if (value.equals("true") && !d.getName().matches("js\\.(regexp-static-result|async-stack-traces|java-package-globals|interop-complete-promises|foreign-object-prototype|foreign-hash-properties|load-from-url|load-from-classpath)")) {
                bad.add(d.getName());
            }
        }
        return info("on by default (review): " + bad + "; all: " + out);
    }

    // ---------------------------------------------------------------------------------------------------- runaway code

    /** Runs {@code js} on a virtual thread, interrupts it after 300 ms and reports how long that took and what follows. */
    static Result interruptCase(String js, int unused) throws Exception {
        var c = modContext();
        var thrown = new AtomicReference<Throwable>();
        var started = new CountDownLatch(1);
        var thread = Thread.ofVirtual().start(() -> {
            started.countDown();
            try {
                c.eval("js", js);
            } catch (Throwable t) {
                thrown.set(t);
            }
        });
        started.await();
        Thread.sleep(300);
        long t0 = System.nanoTime();
        try {
            c.interrupt(Duration_ofSeconds(10));
        } catch (TimeoutException e) {
            c.close(true);
            return fail("interrupt() timed out after 10 s; close(true) used");
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        thread.join(10_000);
        String after;
        try {
            after = "context afterwards: " + eval(c, "1 + 1");
        } catch (Exception e) {
            after = "context afterwards: " + describe(e);
        }
        c.close(true);
        var t = thrown.get();
        var detail = "interrupt returned after " + ms + " ms; thread saw " + (t == null ? "normal end" : describe(t)) + "; " + after;
        if (t instanceof PolyglotException p && p.isGuestException() && !p.isInterrupted() && js.contains("Atomics.wait")) {
            return pass("Atomics.wait does not block at all here: " + detail);
        }
        return t instanceof PolyglotException p && p.isInterrupted() && ms < 2000 ? pass(detail) : fail(detail);
    }

    static java.time.Duration Duration_ofSeconds(int s) {
        return java.time.Duration.ofSeconds(s);
    }

    static Result cancelBusy() throws Exception {
        var c = modContext();
        var thrown = new AtomicReference<Throwable>();
        var thread = Thread.ofVirtual().start(() -> {
            try {
                c.eval("js", "for (;;) {}");
            } catch (Throwable t) {
                thrown.set(t);
            }
        });
        Thread.sleep(300);
        long t0 = System.nanoTime();
        c.close(true);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        thread.join(10_000);
        var detail = "close(true) returned after " + ms + " ms; thread saw " + describe(thrown.get()) + "; alive: " + thread.isAlive();
        return thrown.get() instanceof PolyglotException p && p.isCancelled() && !thread.isAlive() ? pass(detail) : fail(detail);
    }

    static Result statementLimit() {
        var limits = ResourceLimits.newBuilder().statementLimit(5_000_000, null).build();
        var c = withNatives(modBuilder().resourceLimits(limits).build());
        try {
            long t0 = System.nanoTime();
            String first;
            try {
                c.eval("js", "for (;;) {}");
                first = "no limit hit";
            } catch (PolyglotException e) {
                first = describe(e) + " after " + (System.nanoTime() - t0) / 1_000_000 + " ms";
            }
            String regex;
            try {
                c.resetLimits();
                regex = "regex backtracking is not counted: ";
                t0 = System.nanoTime();
                var v = c.eval("js", "/^(a+)+\\1b$/.test('a'.repeat(22))");
                regex += v + " after " + (System.nanoTime() - t0) / 1_000_000 + " ms";
            } catch (PolyglotException e) {
                regex = "regex: " + describe(e);
            }
            String close;
            try {
                c.close(true);
                close = "close(true) ok";
            } catch (PolyglotException e) {
                close = "close(true): " + describe(e);
            }
            return info(first + "; " + regex + "; " + close);
        } catch (PolyglotException e) {
            return info("unexpected: " + describe(e));
        }
    }

    // ------------------------------------------------------------------------------------------------------- limits

    static Context limited(String option, String value) {
        return withNatives(modBuilder().allowExperimentalOptions(true).option(option, value).build());
    }

    static String attempts(Context c, Map<String, String> cases) {
        var out = new ArrayList<String>();
        for (var e : cases.entrySet()) {
            String r;
            try {
                r = eval(c, "(() => { try { const v = (() => { " + e.getValue() + " })(); return 'no error (' + v + ')'; } "
                    + "catch (err) { return 'caught ' + err.name + ': ' + err.message; } })()");
            } catch (PolyglotException ex) {
                r = "UNCATCHABLE " + describe(ex);
            }
            out.add(e.getKey() + " -> " + r);
        }
        String after;
        try {
            after = "context afterwards: " + eval(c, "'x'.repeat(10).length");
        } catch (Exception ex) {
            after = "context afterwards: " + describe(ex);
        }
        out.add(after);
        return String.join("; ", out);
    }

    static Result limitResult(String r, int expectedCaught) {
        int caught = r.split("caught RangeError", -1).length - 1;
        return caught >= expectedCaught && !r.contains("UNCATCHABLE") && r.contains("context afterwards: 10") ? pass(r) : fail(r);
    }

    static Result stringLimit() {
        try (var c = limited("js.string-length-limit", String.valueOf(1 << 20))) {
            var m = new LinkedHashMap<String, String>();
            m.put("repeat", "return 'x'.repeat(2 << 20).length;");
            m.put("doubling +=", "let s = 'x'; for (;;) s += s;");
            m.put("join", "return new Array(3e6).join('x').length;");
            m.put("JSON.stringify", "return JSON.stringify(new Array(1e6).fill('xx')).length;");
            m.put("padEnd", "return 'x'.padEnd(3 << 20).length;");
            m.put("template", "let s = 'x'.repeat(1 << 19); return `${s}${s}${s}`.length;");
            m.put("String.fromCharCode spread", "return String.fromCharCode.apply(null, new Array(60000).fill(65)).repeat(40).length;");
            return limitResult(attempts(c, m), 7);
        }
    }

    static Result typedArrayLimit() {
        try (var c = limited("js.max-typed-array-length", String.valueOf(1 << 20))) {
            var m = new LinkedHashMap<String, String>();
            m.put("new Uint8Array(2 Mi)", "return new Uint8Array(2 << 20).length;");
            m.put("new Float64Array(2 Mi)", "return new Float64Array(2 << 20).length;");
            m.put("new ArrayBuffer(64 MiB)", "return new ArrayBuffer(64 << 20).byteLength;");
            m.put("view on a 64 MiB buffer", "return new Uint8Array(new ArrayBuffer(64 << 20)).length;");
            m.put("new SharedArrayBuffer(64 MiB)", "return new SharedArrayBuffer(64 << 20).byteLength;");
            m.put("resizable ArrayBuffer", "const b = new ArrayBuffer(1, { maxByteLength: 256 << 20 }); b.resize(200 << 20); return b.byteLength;");
            return info(attempts(c, m) + " (the option limits ArrayBuffer allocations too)");
        }
    }

    static Result applyLimit() {
        try (var c = limited("js.max-apply-argument-length", "100000")) {
            var m = new LinkedHashMap<String, String>();
            m.put("Function.prototype.apply 200k", "return Math.max.apply(null, new Array(200000).fill(1));");
            m.put("Reflect.apply 200k", "return Reflect.apply(Math.max, null, new Array(200000).fill(1));");
            m.put("spread call 200k", "return Math.max(...new Array(200000).fill(1));");
            m.put("apply 50k (allowed)", "return Math.max.apply(null, new Array(50000).fill(1));");
            return info(attempts(c, m));
        }
    }

    static Result functionArgumentsLimit() {
        try (var c = limited("js.function-arguments-limit", "1000")) {
            var m = new LinkedHashMap<String, String>();
            m.put("spread call 2000", "return ((...a) => a.length)(...new Array(2000).fill(1));");
            m.put("apply 2000", "return ((...a) => a.length).apply(null, new Array(2000).fill(1));");
            m.put("new Function with 2000 params", "return new Function(Array.from({ length: 2000 }, (_, i) => 'p' + i).join(','), 'return 1').length;");
            return info(attempts(c, m));
        }
    }

    static Result prototypeChainLimit() {
        try (var c = limited("js.max-prototype-chain-length", "1000")) {
            var m = new LinkedHashMap<String, String>();
            m.put("Object.create chain 5000", "let o = {}; for (let i = 0; i < 5000; i++) o = Object.create(o); return 'built';");
            m.put("setPrototypeOf chain 5000", "let o = {}; for (let i = 0; i < 5000; i++) { const n = {}; Object.setPrototypeOf(n, o); o = n; } return 'built';");
            return info(attempts(c, m));
        }
    }

    static Result defaults() {
        try (var c = modContext()) {
            var m = new LinkedHashMap<String, String>();
            m.put("'x'.repeat(2**30)", "return 'x'.repeat(2 ** 30).length;");
            m.put("new Uint8Array(2**31)", "return new Uint8Array(2 ** 31).length;");
            m.put("new ArrayBuffer(2**32)", "return new ArrayBuffer(2 ** 32).byteLength;");
            m.put("[].length = 2**32", "const a = []; a.length = 2 ** 32; return a.length;");
            m.put("new Array(2**32 - 1) (sparse)", "return new Array(2 ** 32 - 1).length;");
            return info(attempts(c, m) + " (string limit ~1 Gi chars and typed arrays ~2 Gi elements by default: one call can ask for GiBs)");
        }
    }

    // --------------------------------------------------------------------------------------------------- stack depth

    static Result recursion(boolean virtual) throws Exception {
        var result = new AtomicReference<String>();
        Runnable r = () -> {
            try (var c = modContext()) {
                var depth = eval(c, "(() => { let d = 0; function f() { d++; f(); } try { f(); } catch (e) { return d + ' ' + e.name + ': ' + e.message; } })()");
                result.set("depth " + depth + "; context afterwards: " + eval(c, "[1, 2, 3].map(x => x * 2).join(',')"));
            } catch (Throwable t) {
                result.set("UNCAUGHT " + describe(t));
            }
        };
        var thread = virtual ? Thread.ofVirtual().start(r) : Thread.ofPlatform().start(r);
        thread.join();
        return result.get().startsWith("UNCAUGHT") ? fail(result.get()) : pass(result.get());
    }

    static Result hostRecursion(Bridge bridge) throws Exception {
        var result = new AtomicReference<String>();
        Thread.ofVirtual().start(() -> {
            try (var c = withNatives(modBuilder().build(), bridge)) {
                var r = eval(c, "(() => { let d = 0; function f() { d++; natives.fs.callback(f); } "
                    + "try { f(); return 'no error'; } catch (e) { return 'depth ' + d + ', caught ' + e.name + ': ' + e.message; } })()");
                result.set(r + "; context afterwards: " + eval(c, "1 + 1"));
            } catch (Throwable t) {
                result.set("UNCAUGHT " + describe(t));
            }
        }).join();
        var r = result.get();
        var leaked = leak(r);
        if (r.startsWith("UNCAUGHT") || leaked != null) return bridge == Bridge.THROWABLE ? info("not enough: " + r) : fail(r);
        return pass(r);
    }

    static Result deepBuiltins() throws Exception {
        var result = new AtomicReference<String>();
        Thread.ofVirtual().start(() -> {
            try (var c = modContext()) {
                var m = new LinkedHashMap<String, String>();
                m.put("JSON.parse 1e6 nested arrays", "return typeof JSON.parse('['.repeat(1e6) + ']'.repeat(1e6));");
                m.put("JSON.stringify 1e5 nested", "let o = []; for (let i = 0; i < 1e5; i++) o = [o]; return JSON.stringify(o).length;");
                m.put("RegExp 1e5 nested groups", "return new RegExp('('.repeat(1e5) + 'a' + ')'.repeat(1e5)).test('a');");
                m.put("structured toString of 1e5 nested", "let o = []; for (let i = 0; i < 1e5; i++) o = [o]; return String(o).length;");
                result.set(attempts(c, m));
            } catch (Throwable t) {
                result.set("UNCAUGHT " + describe(t));
            }
        }).join();
        var r = result.get();
        return r.contains("UNCAUGHT") ? fail(r) : info(r);
    }

    // ----------------------------------------------------------------------------------------------- sandbox policy

    static Result policy(SandboxPolicy policy) {
        var out = new ByteArrayOutputStream();
        try (var own = Engine.newBuilder("js").sandbox(policy).out(out).err(out).option("engine.WarnInterpreterOnly", "false").build();
             var c = modBuilder().engine(own).sandbox(policy).out(out).err(out).build()) {
            return info(policy + " accepted: " + eval(c, "typeof Java + ' ' + typeof globalThis"));
        } catch (Exception e) {
            var msg = describe(e);
            var first = policy + " rejected: " + (msg.length() > 400 ? msg.substring(0, 400) + "…" : msg);
            // Second try: the policy's own HostAccess preset (no mutable target mappings) with otherwise the mod options.
            var preset = policy == SandboxPolicy.CONSTRAINED ? HostAccess.CONSTRAINED : policy == SandboxPolicy.ISOLATED ? HostAccess.ISOLATED : HostAccess.UNTRUSTED;
            try (var own = Engine.newBuilder("js").sandbox(policy).out(out).err(out).option("engine.WarnInterpreterOnly", "false").build();
                 var c = withNatives(modBuilder().engine(own).allowHostAccess(preset).sandbox(policy).out(out).err(out).build())) {
                return info(first + " || with HostAccess." + policy + ": accepted; natives.fs.read() = " + eval(c, "natives.fs.read()")
                    + ", typeof Java: " + eval(c, "typeof Java"));
            } catch (Exception e2) {
                var msg2 = describe(e2);
                return info(first + " || with HostAccess." + policy + ": " + (msg2.length() > 300 ? msg2.substring(0, 300) + "…" : msg2));
            }
        }
    }

    static Result sandboxLimits() throws Exception {
        var result = new AtomicReference<String>();
        // On a platform thread: CPU time of virtual threads is not available (see the virtual-thread line below).
        var thread = Thread.ofPlatform().start(() -> result.set(sandboxLimitsOn("platform thread")));
        thread.join();
        var virtual = new AtomicReference<String>();
        Thread.ofVirtual().start(() -> virtual.set(sandboxLimitsOn("virtual thread"))).join();
        return info(result.get() + " || " + virtual.get());
    }

    static String sandboxLimitsOn(String where) {
        var out = new ArrayList<String>();
        out.add(where);
        var scripts = Map.of(
            "sandbox.MaxHeapMemory", "let a = []; for (;;) a.push(new Array(1e5).fill(1));",
            "sandbox.MaxCPUTime", "for (;;) {}",
            "sandbox.MaxStackFrames", "function f(d) { return f(d + 1); } f(0);",
            "sandbox.MaxASTDepth", "eval('(' .repeat(2000) + '1' + ')'.repeat(2000));",
            "sandbox.MaxThreads", "1",
            "sandbox.MaxOutputStreamSize", "1");
        for (var kv : List.of(
            Map.entry("sandbox.MaxHeapMemory", "64MB"), Map.entry("sandbox.MaxCPUTime", "1s"),
            Map.entry("sandbox.MaxStackFrames", "1000"), Map.entry("sandbox.MaxASTDepth", "1000"),
            Map.entry("sandbox.MaxThreads", "1"), Map.entry("sandbox.MaxOutputStreamSize", "1MB"))) {
            try (var own = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build();
                 var c = modBuilder().engine(own).allowExperimentalOptions(true).option(kv.getKey(), kv.getValue()).build()) {
                long t0 = System.nanoTime();
                String r;
                try {
                    c.eval("js", scripts.get(kv.getKey()));
                    r = "accepted, script ended normally";
                } catch (PolyglotException e) {
                    r = "accepted, script stopped after " + (System.nanoTime() - t0) / 1_000_000 + " ms: " + describe(e);
                }
                out.add(kv.getKey() + ": " + (r.length() > 220 ? r.substring(0, 220) + "…" : r));
            } catch (Exception e) {
                var msg = describe(e);
                out.add(kv.getKey() + ": " + (msg.length() > 220 ? msg.substring(0, 220) + "…" : msg));
            }
        }
        return String.join("; ", out);
    }
}
