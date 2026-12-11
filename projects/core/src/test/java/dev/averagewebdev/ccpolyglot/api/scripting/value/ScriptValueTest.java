// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** {@link ScriptValue}: conversion from and to Java, the number rule, limits and cycles. */
class ScriptValueTest {
    private record Point(int x, String label) {
    }

    private enum Colour { RED }

    @Test
    void primitives_convert() throws ScriptException {
        assertSame(Absent.INSTANCE, ScriptValue.from(null));
        assertSame(Bool.TRUE, ScriptValue.from(true));
        assertEquals(Int.of(3), ScriptValue.from(3));
        assertEquals(Int.of(3), ScriptValue.from(3.0));
        assertEquals(new Float(3.5), ScriptValue.from(3.5));
        assertEquals(Text.of("a"), ScriptValue.from("a"));
        assertEquals(Text.of("x"), ScriptValue.from('x'));
        assertEquals(Text.of("RED"), ScriptValue.from(Colour.RED));
        assertSame(Absent.INSTANCE, ScriptValue.from(Optional.empty()));
        assertEquals(Int.of(1), ScriptValue.from(Optional.of(1)));
    }

    @Test
    void numbers_are_ints_only_when_integral() {
        assertInstanceOf(Int.class, ScriptValue.number(-7.0));
        assertInstanceOf(Float.class, ScriptValue.number(-0.0));
        assertInstanceOf(Float.class, ScriptValue.number(Double.NaN));
        assertInstanceOf(Float.class, ScriptValue.number(Double.POSITIVE_INFINITY));
        assertInstanceOf(Float.class, ScriptValue.number(1e300));
        assertSame(Int.of(5), Int.of(5));
    }

    @Test
    void containers_convert_in_order() throws ScriptException {
        var map = new LinkedHashMap<String, Object>();
        map.put("b", 1);
        map.put("a", List.of("x", 2.5));
        map.put("skipped", null);
        var value = assertInstanceOf(MapValue.class, ScriptValue.from(ScriptObject.of(map)));

        assertEquals(List.of("b", "a", "skipped"), List.copyOf(value.entries().keySet()));
        assertEquals(1, value.getInt("b"));
        assertEquals(ListValue.of(Text.of("x"), new Float(2.5)), value.getList("a"));
        assertSame(Absent.INSTANCE, value.get("skipped"));
        assertNull(value.get("missing"));
        assertSame(Absent.INSTANCE, value.getOrAbsent("missing"));
    }

    @Test
    void records_and_arrays_convert() throws ScriptException {
        assertEquals(
            MapValue.builder(2).put("x", Int.of(1)).put("label", Text.of("p")).build(),
            ScriptValue.from(new Point(1, "p"))
        );
        assertEquals(ListValue.of(Int.of(1), Int.of(2)), ScriptValue.from(new int[]{ 1, 2 }));
        assertEquals(ListValue.of(Text.of("a"), Absent.INSTANCE), ScriptValue.from(new Object[]{ "a", null }));
        assertEquals(KeyedValue.of(Map.of(Int.of(1), Text.of("one"))), ScriptValue.from(Map.of(1, "one")));
    }

    @Test
    void the_java_type_decides() throws ScriptException {
        // A map is a map (its keys keep their type), a set a set, a record and a ScriptObject an object.
        var map = new LinkedHashMap<Object, Object>();
        map.put(1, "one");
        map.put("two", 2);
        var keyed = assertInstanceOf(KeyedValue.class, ScriptValue.from(map));
        assertEquals(List.of(Int.of(1), Text.of("two")), List.copyOf(keyed.entries().keySet()));
        assertEquals(ScriptValue.Type.MAP, keyed.type());

        var set = assertInstanceOf(SetValue.class, ScriptValue.from(new java.util.LinkedHashSet<>(List.of("b", "a"))));
        assertEquals(List.of(Text.of("b"), Text.of("a")), List.copyOf(set.items()));
        // A set of objects has no JS Set form that survives every language: a list.
        assertInstanceOf(ListValue.class, ScriptValue.from(java.util.Set.of(new Point(1, "p"))));

        // Inside a ScriptObject, every map is an object too.
        var open = ScriptObject.<String, Object>of(Map.of("nested", Map.of("k", 1)));
        var object = assertInstanceOf(MapValue.class, ScriptValue.from(open));
        assertInstanceOf(MapValue.class, object.get("nested"));
        // Outside one, a map in a record is a map.
        record Holder(Map<String, Integer> counts) {
        }
        var holder = assertInstanceOf(MapValue.class, ScriptValue.from(new Holder(Map.of("k", 1))));
        assertInstanceOf(KeyedValue.class, holder.get("counts"));
    }

    @Test
    void bytes_are_copied() throws ScriptException {
        var raw = new byte[]{ 1, 2, 3 };
        var value = assertInstanceOf(Bytes.class, ScriptValue.from(raw));
        raw[0] = 9;
        assertEquals(1, value.get(0));
        assertEquals(Bytes.of(new byte[]{ 1, 2, 3 }), ScriptValue.from(ByteBuffer.wrap(new byte[]{ 1, 2, 3 })));
        assertTrue(value.buffer().isReadOnly());
    }

    @Test
    void other_objects_become_handles() throws ScriptException {
        var target = new Object();
        var value = assertInstanceOf(Handle.class, ScriptValue.from(target));
        assertSame(target, value.target());
        assertEquals(ScriptValue.Type.OBJECT, value.type());
    }

    @Test
    void to_java_round_trips() throws ScriptException {
        var map = new LinkedHashMap<String, Object>();
        map.put("n", 1L);
        map.put("f", 1.5);
        map.put("s", "x");
        map.put("l", List.of(true, "y"));
        var value = ScriptValue.from(map);

        var java = value.toJava();
        assertEquals(map, java);
        var javaMap = assertInstanceOf(Map.class, java);
        assertThrows(UnsupportedOperationException.class, javaMap::clear);
        assertEquals(value, ScriptValue.from(java));
    }

    @Test
    void shared_references_are_not_cycles() throws ScriptException {
        var shared = List.of(1);
        var value = assertInstanceOf(ListValue.class, ScriptValue.from(List.of(shared, shared)));
        assertEquals(value.get(0), value.get(1));
    }

    @Test
    void cycles_are_refused() {
        var list = new ArrayList<Object>();
        list.add(list);
        var error = assertThrows(ScriptException.class, () -> ScriptValue.from(list)).getError();
        assertEquals(ScriptError.Kind.ARGUMENT_VALUE, error.kind());

        var map = new HashMap<String, Object>();
        map.put("self", List.of(map));
        assertThrows(ScriptException.class, () -> ScriptValue.from(map));
    }

    @Test
    void limits_are_enforced() throws ScriptException {
        Object nested = 1;
        for (var i = 0; i < 10; i++) nested = List.of(nested);
        var deep = nested;

        assertEquals(ScriptError.Kind.LIMIT,
            assertThrows(ScriptException.class, () -> ScriptValue.from(deep, new ScriptValue.Limits(5, 100))).getError().kind());
        assertEquals(ScriptError.Kind.LIMIT,
            assertThrows(ScriptException.class, () -> ScriptValue.from(List.of(1, 2, 3, 4), new ScriptValue.Limits(5, 3))).getError().kind());
        assertInstanceOf(ListValue.class, ScriptValue.from(deep, new ScriptValue.Limits(20, 100)));
    }

    @Test
    void typed_getters_fail_with_neutral_names() throws ScriptException {
        var map = MapValue.builder(1).put("a", Text.of("x")).build();
        var error = assertThrows(ScriptException.class, () -> map.getInt("a")).getError();
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals("bad field 'a' (number expected, got string)", error.message());

        var list = ListValue.of(Bool.TRUE);
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, assertThrows(ScriptException.class, () -> list.getString(0)).getError().kind());
        assertEquals(Optional.empty(), map.optLong("missing"));
    }

    @Test
    void type_names_are_neutral() {
        assertEquals("nothing", ScriptValues.getType(null));
        assertEquals("number", ScriptValues.getType(1));
        assertEquals("string", ScriptValues.getType("x"));
        assertEquals("list", ScriptValues.getType(List.of()));
        assertEquals("map", ScriptValues.getType(Map.of()));
        assertEquals("bytes", ScriptValues.getType(new byte[0]));
        assertEquals("object", ScriptValues.getType(new Object()));
    }
}
