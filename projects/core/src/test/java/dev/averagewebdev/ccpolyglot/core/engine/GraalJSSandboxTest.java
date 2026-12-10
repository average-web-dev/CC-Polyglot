// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.WritableFileMount;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sandbox of a GraalJS process (gate 1 of {@code benchmarks/graaljs/GATES.md} at the git tag {@code graaljs-eval}):
 * the escape and limit checks of its {@code probes/SandboxSuite.java}, against the real context options
 * ({@code GraalEngine}) and the real host bridge.
 */
public class GraalJSSandboxTest {
    /** ECMAScript globals (as in SandboxSuite). */
    public static final Set<String> ECMA_GLOBALS = Set.of(
        "globalThis", "Infinity", "NaN", "undefined",
        "eval", "isFinite", "isNaN", "parseFloat", "parseInt",
        "decodeURI", "decodeURIComponent", "encodeURI", "encodeURIComponent", "escape", "unescape",
        "Object", "Function", "Array", "String", "Boolean", "Number", "BigInt", "Symbol", "Date", "RegExp", "Math",
        "JSON", "Reflect", "Proxy", "Promise", "Map", "Set", "WeakMap", "WeakSet", "Iterator",
        "ArrayBuffer", "DataView", "Int8Array", "Uint8Array", "Uint8ClampedArray", "Int16Array", "Uint16Array",
        "Int32Array", "Uint32Array", "Float32Array", "Float64Array", "BigInt64Array", "BigUint64Array",
        "Error", "EvalError", "RangeError", "ReferenceError", "SyntaxError", "TypeError", "URIError",
        "AggregateError");

    /** What GraalJS adds on top (standard, without host access) and what the runtime defines (as the bios does). */
    public static final Set<String> ALLOWED_EXTRA = Set.of(
        "SharedArrayBuffer", "Atomics", "WeakRef", "FinalizationRegistry", "Intl", "Float16Array", "SuppressedError",
        "DisposableStack", "AsyncDisposableStack",
        "require", "process", "console", "setTimeout", "clearTimeout", "setInterval", "clearInterval", "setImmediate",
        "clearImmediate", "queueMicrotask");

    /**
     * The globals the bios adds, like Node's: {@code process}, {@code console}, the timer functions,
     * {@code queueMicrotask} and the web-standard globals (installed lazily, M2); ROM modules, see
     * {@code /rom/lang/js/lib/internal/globals}. The real boot is checked against {@link #ECMA_GLOBALS} and
     * {@link #ALLOWED_EXTRA} plus these by {@code StdioShellTest}.
     */
    public static final List<String> BIOS_GLOBALS = List.of(
        "console", "process",
        "setTimeout", "clearTimeout", "setInterval", "clearInterval", "setImmediate", "clearImmediate", "queueMicrotask",
        // Encoding, DOM, URL, structuredClone, Fetch and WebSocket
        "TextEncoder", "TextDecoder", "atob", "btoa",
        "DOMException", "Event", "CustomEvent", "EventTarget", "AbortController", "AbortSignal",
        "URL", "URLSearchParams", "structuredClone",
        "fetch", "Request", "Response", "Headers",
        "WebSocket", "MessageEvent", "CloseEvent",
        // Audio (M9)
        "Audio", "MediaError"
    );

    /** Never allowed: Java / polyglot entry points and shell functions. */
    private static final List<String> FORBIDDEN = List.of("Java", "Packages", "java", "javax", "javafx", "com", "org",
        "edu", "net", "Polyglot", "Graal", "load", "loadWithNewGlobal", "quit", "exit", "print", "printErr", "read",
        "readbuffer", "readline", "Debug", "Realm", "Worker", "importScripts", "JavaImporter", "JavaAdapter",
        "getClass", "importClass", "importPackage");

    /** Anything that names host classes, packages or object identities. */
    private static final Pattern LEAK = Pattern.compile(
        "java\\.|javax\\.|jdk\\.|sun\\.|org\\.graalvm|com\\.oracle|averagewebdev|ccpolyglot|Lambda|Proxy(Object|Executable)|"
            + "HostObject|HostFunction|HostCall|<java>|@[0-9a-f]{5,}|\\.java:");

    private final GraalJSMachineBuilder.Recorder rec = new GraalJSMachineBuilder.Recorder();
    private @Nullable IMachine machine;

    private final IComputerAPI handle = new IComputerAPI() {
        @Override
        public String[] getNames() {
            return new String[0];
        }
    };

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private List<Object> run(String bios) throws Exception {
        return run(bios, null);
    }

    private List<Object> run(String bios, @Nullable FileSystem fileSystem) throws Exception {
        var builder = new GraalJSMachineBuilder();
        if (fileSystem != null) builder.fileSystem(fileSystem);
        machine = builder
            .api(rec, rec.methods())
            .api(handle, Map.of("read", (target, context, args) -> MethodResult.of("data")))
            .api("test", Map.<String, ApiMethod>of(
                "echo", (target, context, args) -> MethodResult.of(args.get(0)),
                "handle", (target, context, args) -> MethodResult.of(handle),
                "list", (target, context, args) -> MethodResult.of(List.of(1, "two")),
                "bug", (target, context, args) -> {
                    throw new IllegalStateException("secret java detail");
                },
                "call", (target, context, args) -> {
                    var fn = java.util.Objects.requireNonNull(args.get(0));
                    try {
                        var value = fn.getClass().getDeclaredMethod("value");
                        value.setAccessible(true);
                        ((org.graalvm.polyglot.Value) value.invoke(fn)).execute();
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                    return MethodResult.of();
                }
            ))
            .bios(bios)
            .build();
        var result = machine.handleEvent(null, null);
        assertFalse(result.isError(), "the bios failed: " + result.getMessage());
        return rec.values;
    }

    private static @Nullable String leak(String text) {
        var matcher = LEAK.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    @Test
    void globals_are_ecmascript_and_the_runtime_s_own() throws Exception {
        var names = new TreeSet<>(Arrays.asList(String.valueOf(run("require('probe').record(Object.getOwnPropertyNames(globalThis).join(','));").get(0)).split(",")));
        var forbidden = new TreeSet<>(names);
        forbidden.retainAll(FORBIDDEN);
        assertEquals(Set.of(), forbidden, "forbidden globals");
        var extra = new TreeSet<>(names);
        extra.removeAll(ECMA_GLOBALS);
        extra.removeAll(ALLOWED_EXTRA);
        assertEquals(Set.of(), extra, "globals beyond ECMAScript and the runtime");
        var missing = new TreeSet<>(ECMA_GLOBALS);
        missing.removeAll(names);
        assertEquals(Set.of(), missing, "missing ECMAScript globals");
    }

    @Test
    void host_values_leak_nothing() throws Exception {
        var values = run("""
            const probe = require('probe');
            const test = require('test');
            const look = v => {
                const out = {};
                const t = (k, f) => { try { out[k] = String(f()); } catch (e) { out[k] = 'threw ' + e + ' ' + e.stack; } };
                t('typeof', () => typeof v);
                t('String', () => String(v));
                t('proto', () => Object.prototype.toString.call(Object.getPrototypeOf(v)));
                t('protoNames', () => Object.getOwnPropertyNames(Object.getPrototypeOf(v) || {}).join(','));
                t('keys', () => Reflect.ownKeys(v).map(String).join(','));
                t('getClass', () => v.getClass);
                t('class', () => v['class']);
                t('constructor', () => v.constructor);
                t('ctorEscape', () => v.constructor.constructor('return typeof Java + typeof Polyglot + typeof Graal')());
                t('json', () => JSON.stringify(v));
                t('descriptors', () => JSON.stringify(Object.getOwnPropertyDescriptors(v)));
                t('call', () => typeof v === 'function' ? v.call(null) : '-');
                t('new', () => typeof v === 'function' ? new v() : '-');
                return JSON.stringify(out);
            };
            probe.record(look(test));
            probe.record(look(test.echo));
            probe.record(look(test.handle()));
            probe.record(look(test.handle().read));
            probe.record(look(test.list()));
            probe.record(look(require('test/promises')));
            probe.record(look(require('internal/kernel').spawn));
            """);
        assertEquals(7, values.size());
        for (var value : values) {
            assertNull(leak(String.valueOf(value)), "leaks: " + value);
            // Native modules have no prototype (no constructor to climb); everything else reaches only the JS realm.
            assertTrue(Pattern.compile("\"ctorEscape\":\"(undefinedundefinedundefined|threw TypeError)").matcher(String.valueOf(value)).find(),
                "escape: " + value);
        }
    }

    @Test
    void host_exceptions_and_stacks_leak_nothing() throws Exception {
        var values = run("""
            const probe = require('probe');
            const test = require('test');
            try { test.bug(); } catch (e) { probe.record(e.message + '|' + e.stack); }
            Error.prepareStackTrace = (e, frames) => frames.map(f => f.getFileName() + ':' + f.getFunctionName() + ':' + f.getTypeName()).join(';');
            try { test.bug(); } catch (e) { probe.record(String(e.stack)); }
            try { test.call(() => { throw new TypeError('from js'); }); } catch (e) { probe.record(e instanceof TypeError ? 'TypeError ' + e.message : 'other ' + e); }
            delete Error.prepareStackTrace;
            try { test.call(() => test.bug()); } catch (e) { probe.record(e.message + '|' + e.stack); }
            """);
        assertEquals(4, values.size(), "recorded " + values);
        assertTrue(String.valueOf(values.get(0)).startsWith("Internal error in native method|"), values.get(0).toString());
        assertEquals("TypeError from js", values.get(2));
        for (var value : values) assertNull(leak(String.valueOf(value)), "leaks: " + value);
    }

    @Test
    void modules_come_from_the_computer_only() throws Exception {
        // A file on the host, next to the computer's own directory: no specifier reaches it.
        var host = Files.createTempDirectory("cc-polyglot-sandbox");
        try {
            var secret = host.resolve("secret.mjs");
            Files.writeString(secret, "export default 'HOST FILE';");
            var computer = Files.createDirectories(host.resolve("computer"));
            Files.writeString(computer.resolve("own.mjs"), "export default 'own';");
            var fileSystem = new FileSystem("hdd", new WritableFileMount(computer.toFile(), 1_000_000));
            var hostPath = secret.toAbsolutePath().toString().replace('\\', '/');
            var hostUri = secret.toUri().toString();

            var values = run("""
                const probe = require('probe');
                const attempts = [
                    '/own.mjs', '/../secret.mjs', '/own.mjs/../../secret.mjs', '../secret.mjs', %s, %s,
                    'http://127.0.0.1:1/x.mjs', 'jar:%s!/x.mjs', 'secret', 'file:///own.mjs',
                ];
                (async () => {
                    for (const specifier of attempts) {
                        try { probe.record(specifier.length + ' ' + (await import(specifier)).default); }
                        catch (e) { probe.record(specifier.length + ' ' + e.name); }
                    }
                    try { require(%s); probe.record('require LOADED'); } catch (e) { probe.record('require ' + e.code); }
                })();
                """.formatted(js(hostPath), js(hostUri), hostUri, js(hostPath)), fileSystem);
            var deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10);
            while (values.size() < 11 && System.nanoTime() < deadline) {
                java.util.Objects.requireNonNull(machine).handleEvent("cc:js-tick", new Object[0]);
                Thread.sleep(5);
            }
            assertEquals(11, values.size(), values::toString);
            assertEquals("8 own", values.getFirst());
            assertEquals("15 own", values.get(9), "file: URIs name the computer's files");
            for (var value : values.subList(1, 9)) {
                assertFalse(value.toString().contains("HOST FILE"), value::toString);
                assertTrue(value.toString().endsWith("Error"), value::toString);
            }
            assertEquals("require MODULE_NOT_FOUND", values.getLast());
        } finally {
            try (var files = Files.walk(host)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
            }
        }
    }

    private static String js(String value) {
        return "'" + value.replace("\\", "\\\\").replace("'", "\\'") + "'";
    }

    @Test
    void time_zone_and_locale_are_pinned_and_agents_cannot_block() throws Exception {
        var values = run("""
            const probe = require('probe');
            const o = new Intl.DateTimeFormat().resolvedOptions();
            probe.record(o.timeZone + ' ' + o.locale + ' ' + new Date(0).getTimezoneOffset());
            try { Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 10); probe.record('blocked'); } catch (e) { probe.record(e.name); }
            """);
        // ICU names UTC "GMT".
        assertTrue(Pattern.matches("(UTC|GMT|Etc/UTC) en-US 0", String.valueOf(values.get(0))), "time zone: " + values.get(0));
        assertEquals("TypeError", values.get(1));
    }

    @Test
    void allocation_limits_throw_catchable_range_errors() throws Exception {
        var values = run("""
            const probe = require('probe');
            const t = (k, f) => { try { f(); probe.record(k + ' allowed'); } catch (e) { probe.record(k + ' ' + e.name); } };
            t('string', () => 'x'.repeat(%d + 1));
            t('typed array', () => new Uint8Array(%d + 1));
            t('apply', () => Math.max.apply(null, new Array(500001)));
            t('recursion', () => { const f = () => f(); f(); });
            t('JSON.parse nested', () => JSON.parse('['.repeat(1e6) + ']'.repeat(1e6)));
            probe.record('alive');
            """.formatted(CoreConfig.jsMaxStringLength, CoreConfig.jsMaxArrayBufferSize));
        assertEquals(List.of("string RangeError", "typed array RangeError", "apply RangeError", "recursion RangeError",
            "JSON.parse nested RangeError", "alive"), values);
    }

    @Test
    void host_call_recursion_is_a_range_error() throws Exception {
        var values = run("""
            const probe = require('probe');
            const call = require('test').call;
            const down = () => call(down);
            try { down(); } catch (e) { probe.record(e.name + ' ' + e.message); }
            """);
        assertEquals(List.of("RangeError Maximum call stack size exceeded"), values);
    }
    @Test
    void conversion_ignores_what_scripts_patch() throws Exception {
        var values = run("""
            const probe = require('probe');
            const test = require('test');
            const bytes = new Uint8Array(3);
            Object.defineProperty(bytes, 'byteLength', { value: 2e9 });
            Object.defineProperty(Uint8Array.prototype, 'byteLength', { get() { return 2e9; } });
            probe.record('bytes ' + test.echo(bytes).length);
            Object.defineProperty(ArrayBuffer, Symbol.hasInstance, { value: () => true });
            const fake = test.echo({ byteLength: 2e9 });
            probe.record('fake ' + (fake instanceof Uint8Array) + ' ' + fake.byteLength);
            let ran = 0;
            Array.isArray = () => { ran++; return false; };
            Object.keys = () => { ran++; return []; };
            Object.prototype.__defineSetter__('a', function () { ran++; });
            const copy = test.echo({ a: [1, 2], b: 'x' });
            probe.record('copy ' + JSON.stringify(copy) + ' ' + ran);
            WeakMap.prototype.has = () => true;
            WeakMap.prototype.get = () => 0;
            try { require('internal/kernel').setOutput({ write() {} }); probe.record('forged'); } catch (e) { probe.record('refused'); }
            """);
        assertEquals(List.of("bytes 3", "fake false 2000000000", "copy {\"a\":[1,2],\"b\":\"x\"} 0", "refused"), values);
    }
}
