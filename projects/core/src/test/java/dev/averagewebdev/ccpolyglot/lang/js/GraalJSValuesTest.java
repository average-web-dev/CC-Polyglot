// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Conversion of values between JS and Java ({@code JsValues}): arrays round-trip as arrays (#26), and cyclic, deeply
 * nested or getter-bearing objects are rejected or handled without overflowing the Java stack (#20), and binary data
 * crosses as {@code Uint8Array} ⇄ {@link ByteBuffer} / {@code byte[]} (#66).
 */
class GraalJSValuesTest {
    /** Run a init with the {@code probe} recorder and an {@code echo} module, asserting it finishes without error. */
    private List<Object> run(String init) throws Exception {
        return run(init, Map.of());
    }

    private List<Object> run(String init, Map<String, ApiMethod> extra) throws Exception {
        return run(init, extra, 0);
    }

    /** {@link #run(String, Map)}, giving the init more slices until it recorded {@code expected} values. */
    private List<Object> run(String init, Map<String, ApiMethod> extra, int expected) throws Exception {
        var rec = new GraalJSMachineBuilder.Recorder();
        var echo = new HashMap<String, ApiMethod>(extra);
        echo.put("echo", (target, context, args) -> MethodResult.of(args.get(0)));

        var machine = new GraalJSMachineBuilder()
            .api(rec, rec.methods())
            .api("echo", echo)
            .init("var probe = require('probe'); var e = require('echo');\n" + init)
            .build();
        try {
            var result = machine.handleEvent(null, null);
            assertFalse(result.isError(), "init should succeed: " + result.getMessage());
            var deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(60);
            while (rec.values.size() < expected && System.nanoTime() < deadline) {
                result = machine.handleEvent(null, null);
                assertFalse(result.isError(), "init should succeed: " + result.getMessage());
            }
            return List.copyOf(rec.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void arrays_round_trip_as_arrays() throws Exception {
        var values = run("""
            var r = e.echo([10, 20, [30, 'x'], []]);
            probe.record(Array.isArray(r));
            probe.record(r.length);
            probe.record(r[0] + ',' + r[1]);
            probe.record(Array.isArray(r[2]) && r[2][0] === 30 && r[2][1] === 'x');
            probe.record(Array.isArray(r[3]) && r[3].length === 0);
            """);
        assertEquals(List.of(true, 4L, "10,20", true, true), values);
    }

    @Test
    void array_length_survives_and_holes_become_null() throws Exception {
        var values = run("""
            var a = [1, undefined, 3]; a.length = 5;
            var r = e.echo(a);
            probe.record(r.length);
            probe.record(r[1] === null && r[4] === null);
            probe.record(r[2]);
            """);
        assertEquals(List.of(5L, true, 3L), values);
    }

    @Test
    void arrays_reach_java_as_lists() throws Exception {
        var values = run("probe.record([10, 20]); probe.record({ 1: 'a', x: 2 });");
        assertEquals(List.of(10L, 20L), values.get(0));
        // Plain-object keys stay strings (as in JS) and are not shifted.
        assertEquals(Map.of("1", "a", "x", 2L), values.get(1));
    }

    @Test
    void objects_with_integer_keys_round_trip() throws Exception {
        var values = run("""
            var r = e.echo({ 0: 'zero', 1: 'one', name: 'n' });
            probe.record(Array.isArray(r));
            probe.record(r[0] + ',' + r['1'] + ',' + r.name);
            probe.record(Object.keys(r).length);
            """);
        assertEquals(List.of(false, "zero,one,n", 3L), values);
    }

    @Test
    void java_lists_maps_sets_and_objects_keep_their_kind() throws Exception {
        var values = run("""
            var l = e.list();
            probe.record(Array.isArray(l) && l[0] === 'a' && l[1] === 'b');
            var m = e.slots();
            probe.record(m instanceof Map);
            probe.record(m.get(1) + ',' + m.get(3) + ',' + m.has('1'));
            var s = e.tags();
            probe.record(s instanceof Set && s.has('x') && s.size === 2);
            var o = e.object();
            probe.record(Object.getPrototypeOf(o) === Object.prototype && o.inner.k === 1);
            // What a script passes in comes back as it was: a Map stays a Map, an object an object.
            probe.record(e.echo(new Map([[1, 'a']])) instanceof Map);
            probe.record(!(e.echo({ k: 1 }) instanceof Map) && e.echo({ k: 1 }).k === 1);
            probe.record(e.echo(new Set(['x'])) instanceof Set);
            """, Map.of(
            "list", (target, context, args) -> MethodResult.of(List.of("a", "b")),
            // Like inventory.list(): a Java map is a JS Map, its number keys stay numbers.
            "slots", (target, context, args) -> MethodResult.of(Map.of(1, "a", 3, "b")),
            "tags", (target, context, args) -> MethodResult.of(new java.util.LinkedHashSet<>(List.of("x", "y"))),
            "object", (target, context, args) -> MethodResult.of(ScriptObject.of(Map.of("inner", Map.of("k", 1)))),
            "echo", (target, context, args) -> MethodResult.of(args.get(0))
        ));
        assertEquals(List.of(true, true, "a,b,false", true, true, true, true, true), values);
    }

    /** A record with a {@code @Nullable} component, for {@link #null_results_are_null_and_void_results_undefined}. */
    private record Labelled(String name, @Nullable String label) {
    }

    @Test
    void null_results_are_null_and_void_results_undefined() throws Exception {
        var values = run("""
            probe.record(e.none() === undefined);
            probe.record(e.nothing() === null);
            probe.record(e.list()[1] === null);
            var r = e.record();
            probe.record(r.label === null && 'label' in r);
            """, Map.of(
            "none", (target, context, args) -> MethodResult.of(),
            // A @Nullable return (`T | null` in the generated types) that is null.
            "nothing", (target, context, args) -> MethodResult.of((Object) null),
            "list", (target, context, args) -> MethodResult.of(java.util.Arrays.asList("a", null)),
            "record", (target, context, args) -> MethodResult.of(new Labelled("x", null))
        ));
        assertEquals(List.of(true, true, true, true), values);
    }

    @Test
    void recursive_object_throws_js_error() throws Exception {
        var values = run("""
            var a = {}; a.self = a;
            try { probe.record(a); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            var b = []; b.push(b);
            try { e.echo(b); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            """);
        assertEquals(2, values.size());
        for (var value : values) {
            assertInstanceOf(String.class, value);
            assertContains((String) value, "Cannot serialise recursive object");
        }
    }

    @Test
    void shared_references_are_copies() throws Exception {
        var values = run("""
            var x = { v: 1 };
            var r = e.echo({ a: x, b: x, c: [x, x] });
            probe.record(r.a.v + r.b.v + r.c[0].v + r.c[1].v);
            // Values are trees (D2): a shared reference arrives as a copy.
            probe.record(r.a === r.b);
            // A DAG with 2^100 paths is too large as a tree: refused once the limit is reached, not walked.
            var dag = { leaf: true };
            for (var i = 0; i < 100; i++) dag = { l: dag, r: dag };
            try { e.echo(dag); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            """, Map.of(), 3);
        assertEquals(List.of(4L, false), values.subList(0, 2));
        assertContains((String) values.get(2), "too many values");
    }

    @Test
    void deeply_nested_object_throws_js_error() throws Exception {
        var values = run("""
            function nest(n) { var o = {}; var root = o; for (var i = 0; i < n; i++) { o.c = {}; o = o.c; } return root; }
            var ok = e.echo(nest(100));
            probe.record(typeof ok.c.c.c);
            try { e.echo(nest(100000)); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            """);
        assertEquals("object", values.get(0));
        assertContains((String) values.get(1), "nested too deeply");
    }

    @Test
    void getters_are_not_invoked() throws Exception {
        var values = run("""
            var called = false;
            var o = { plain: 1 };
            Object.defineProperty(o, 'g', { get: function () { called = true; return 2; }, enumerable: true });
            var a = [1];
            Object.defineProperty(a, 1, { get: function () { called = true; return 2; }, enumerable: true });
            var r = e.echo({ o: o, a: a });
            probe.record(called);
            probe.record(r.o.plain + ',' + ('g' in r.o) + ',' + r.a.length + ',' + (1 in r.a));
            """);
        // The getter's array slot is not read: it arrives as null.
        assertEquals(List.of(false, "1,false,2,true"), values);
    }

    @Test
    void cyclic_java_map_is_refused() throws Exception {
        var values = run("""
            try { e.cyclic(); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            """, Map.of("cyclic", (target, context, args) -> {
            var map = new HashMap<String, Object>();
            map.put("name", "root");
            map.put("self", map);
            return MethodResult.of(map);
        }));
        assertContains((String) values.get(0), "recursive");
    }

    private static byte[] allBytes() {
        var bytes = new byte[256];
        for (var i = 0; i < 256; i++) bytes[i] = (byte) i;
        return bytes;
    }

    /** {@code bytes(x)} returns {@code x} as read by {@link dev.averagewebdev.ccpolyglot.api.scripting.IArguments#getBytes}. */
    private static final Map<String, ApiMethod> BYTES = Map.of(
        "all", (target, context, args) -> MethodResult.of(allBytes()),
        "buffer", (target, context, args) -> MethodResult.of(ByteBuffer.wrap(allBytes()).position(250)),
        "empty", (target, context, args) -> MethodResult.of(new byte[0]),
        "large", (target, context, args) -> {
            var bytes = new byte[4 * 1024 * 1024];
            new Random(42).nextBytes(bytes);
            return MethodResult.of(bytes);
        },
        "bytes", (target, context, args) -> {
            var buffer = args.getBytes(0);
            var out = new byte[buffer.remaining()];
            buffer.get(out);
            return MethodResult.of(out);
        }
    );

    @Test
    void java_bytes_become_uint8_arrays() throws Exception {
        var values = run("""
            var a = e.all();
            probe.record(a instanceof Uint8Array);
            var ok = a.length === 256;
            for (var i = 0; i < 256; i++) ok = ok && a[i] === i;
            probe.record(ok);
            var b = e.buffer();
            probe.record(b instanceof Uint8Array && b.length === 6 && b[0] === 250 && b[5] === 255);
            var z = e.empty();
            probe.record(z instanceof Uint8Array && z.length === 0);
            // Every call returns a fresh array.
            a[0] = 9;
            probe.record(e.all()[0]);
            """, BYTES);
        assertEquals(List.of(true, true, true, true, 0L), values);
    }

    @Test
    void all_byte_values_round_trip() throws Exception {
        var values = run("""
            var a = e.all();
            probe.record(a);
            var r = e.echo(a);
            probe.record(r instanceof Uint8Array && r !== a && r.length === 256);
            var ok = true;
            for (var i = 0; i < 256; i++) ok = ok && r[i] === i;
            probe.record(ok);
            """, BYTES);
        assertTrue(assertInstanceOf(ByteBuffer.class, values.get(0)).isReadOnly());
        assertArrayEquals(allBytes(), bytesOf(values.get(0)));
        assertEquals(List.of(true, true), values.subList(1, 3));
    }

    @Test
    void empty_and_large_arrays_round_trip() throws Exception {
        var values = run("""
            var z = e.echo(new Uint8Array(0));
            probe.record(z instanceof Uint8Array && z.length === 0);
            probe.record(e.bytes(new ArrayBuffer(0)).length);
            var l = e.large();
            probe.record(l.length);
            probe.record(e.bytes(l));
            """, BYTES);
        assertEquals(List.of(true, 0L, 4194304L), values.subList(0, 3));
        var expected = new byte[4 * 1024 * 1024];
        new Random(42).nextBytes(expected);
        assertArrayEquals(expected, bytesOf(values.get(3)));
    }

    @Test
    void every_binary_view_passes_its_own_bytes() throws Exception {
        var values = run("""
            probe.record(e.bytes(new Int8Array([-1, 127, -128])));
            probe.record(e.bytes(new Uint16Array([0x0201])));
            var buffer = new Uint8Array([1, 2, 3, 4, 5, 6]).buffer;
            probe.record(e.bytes(new DataView(buffer, 1, 2)));
            probe.record(e.bytes(new Uint8Array(buffer).subarray(4)));
            probe.record(e.bytes(buffer));
            probe.record(e.bytes('A\u00ff'));
            try { e.bytes(42); probe.record('no error'); } catch (err) { probe.record(String(err.message)); }
            """, BYTES);
        assertArrayEquals(new byte[]{ -1, 127, -128 }, bytesOf(values.get(0)));
        // Little-endian, as in every JS engine.
        assertArrayEquals(new byte[]{ 1, 2 }, bytesOf(values.get(1)));
        assertArrayEquals(new byte[]{ 2, 3 }, bytesOf(values.get(2)));
        assertArrayEquals(new byte[]{ 5, 6 }, bytesOf(values.get(3)));
        assertArrayEquals(new byte[]{ 1, 2, 3, 4, 5, 6 }, bytesOf(values.get(4)));
        assertArrayEquals(new byte[]{ 65, -1 }, bytesOf(values.get(5)));
        assertContains((String) values.get(6), "string or Uint8Array");
    }

    @Test
    void nested_binary_data_round_trips_as_a_copy() throws Exception {
        var values = run("""
            var data = new Int8Array([1, -2]);
            var r = e.echo({ data: data, list: [data] });
            data[0] = 7;
            probe.record(r.data instanceof Uint8Array && r.list[0] instanceof Uint8Array);
            probe.record(r.data[0] + ',' + r.data[1] + ',' + r.list[0][1]);
            """);
        assertEquals(List.of(true, "1,254,254"), values);
    }

    private byte[] bytesOf(Object value) {
        var buffer = assertInstanceOf(ByteBuffer.class, value);
        var bytes = new byte[buffer.remaining()];
        buffer.get(buffer.position(), bytes);
        return bytes;
    }

    private void assertContains(String actual, String expected) {
        if (!actual.contains(expected)) {
            throw new AssertionError("Expected \"" + actual + "\" to contain \"" + expected + "\"");
        }
    }
}
