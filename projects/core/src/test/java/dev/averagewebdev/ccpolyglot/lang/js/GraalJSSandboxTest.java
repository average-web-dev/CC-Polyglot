// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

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
 * What is left of the sandbox checks of GraalJS (gate 1 of {@code benchmarks/graaljs/GATES.md} at the git tag
 * {@code graaljs-eval}, its {@code probes/SandboxSuite.java}) after Phase 19.8 made them the escape and limit cases of
 * the conformance suite ({@code dev.averagewebdev.ccpolyglot.conformance}): the pinned list of globals and what needs
 * GraalJS's internals (a guest function called through its polyglot {@code Value}).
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

    /** What GraalJS adds on top (standard, without host access) and what the runtime defines (as init does). */
    public static final Set<String> ALLOWED_EXTRA = Set.of(
        "SharedArrayBuffer", "Atomics", "WeakRef", "FinalizationRegistry", "Intl", "Float16Array", "SuppressedError",
        "DisposableStack", "AsyncDisposableStack",
        "require", "process", "console", "setTimeout", "clearTimeout", "setInterval", "clearInterval", "setImmediate",
        "clearImmediate", "queueMicrotask");

    /**
     * The globals init (/rom/os/init.ts) adds, like Node's: {@code process}, {@code console}, the timer functions,
     * {@code queueMicrotask} and the web-standard globals (installed lazily, M2); ROM modules, see
     * {@code /rom/lib/internal/globals}. The real boot is checked against {@link #ECMA_GLOBALS} and
     * {@link #ALLOWED_EXTRA} plus these by {@code StdioShellTest}.
     */
    public static final List<String> INIT_GLOBALS = List.of(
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

    @AfterEach
    void close() {
        if (machine != null) machine.close();
    }

    private List<Object> run(String init) throws Exception {
        machine = new GraalJSMachineBuilder()
            .api(rec, rec.methods())
            .api("test", Map.<String, ApiMethod>of(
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
            .init(init)
            .build();
        var result = machine.handleEvent(null, null);
        assertFalse(result.isError(), "the init failed: " + result.getMessage());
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
    void errors_through_guest_callbacks_leak_nothing() throws Exception {
        // A guest function that native code calls (through the polyglot Value, as a callback does): its own error passes
        // through unchanged, a host error inside it leaks nothing. The rest of the escape checks are the conformance
        // suite's escape.* cases.
        var values = run("""
            const probe = require('probe');
            const test = require('test');
            try { test.call(() => { throw new TypeError('from js'); }); } catch (e) { probe.record(e instanceof TypeError ? 'TypeError ' + e.message : 'other ' + e); }
            try { test.call(() => test.bug()); } catch (e) { probe.record(e.message + '|' + e.stack); }
            """);
        assertEquals(2, values.size(), "recorded " + values);
        assertEquals("TypeError from js", values.get(0));
        assertTrue(String.valueOf(values.get(1)).startsWith("Internal error in native method|"), values.get(1).toString());
        for (var value : values) assertNull(leak(String.valueOf(value)), "leaks: " + value);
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
}
