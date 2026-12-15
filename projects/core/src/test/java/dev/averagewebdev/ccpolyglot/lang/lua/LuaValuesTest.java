// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LuaValuesTest {
    private static final LuaValues VALUES = new LuaValues(LuaValues.NO_HANDLES);

    private static ScriptValue roundTrip(ScriptValue value) throws LuaError, ScriptException {
        return VALUES.toValue(VALUES.toLua(value));
    }

    @Test
    void scalarsRoundTrip() throws Exception {
        assertSame(Absent.INSTANCE, roundTrip(Absent.INSTANCE));
        assertSame(Bool.TRUE, roundTrip(Bool.TRUE));
        assertEquals(Int.of(42), roundTrip(Int.of(42)));
        assertEquals(Int.of(1L << 40), roundTrip(Int.of(1L << 40)));
        assertEquals(new Float(1.5), roundTrip(new Float(1.5)));
        assertEquals(Text.of("hé"), roundTrip(Text.of("hé")));
    }

    @Test
    void integralNumbersAreIntegers() throws Exception {
        assertEquals(Int.of(3), VALUES.toValue(ValueFactory.valueOf(3.0)));
        assertEquals(new Float(1e300), VALUES.toValue(ValueFactory.valueOf(1e300)));
    }

    @Test
    void textIsUtf8AndOtherBytesAreBytes() throws Exception {
        var text = (org.squiddev.cobalt.LuaString) VALUES.toLua(Text.of("café ✓ 𝄞"));
        assertEquals("café ✓ 𝄞".getBytes(java.nio.charset.StandardCharsets.UTF_8).length, text.length());
        assertEquals(Text.of("café ✓ 𝄞"), VALUES.toValue(text));
        var bytes = Bytes.of(new byte[]{ 'a', (byte) 0xff });
        assertEquals(bytes, VALUES.toValue(VALUES.toLua(bytes)));
    }

    @Test
    void listsAreSequencesFromOne() throws Exception {
        var list = ListValue.of(Text.of("a"), Int.of(2), ListValue.of(Bool.FALSE));
        var table = (LuaTable) VALUES.toLua(list);
        assertEquals("a", table.rawget(1).toString());
        assertEquals(3, table.length());
        assertEquals(list, VALUES.toValue(table));
    }

    @Test
    void mapsHaveStringKeys() throws Exception {
        var map = MapValue.of(Map.of("x", Int.of(1), "nested", MapValue.of(Map.of("y", Text.of("z")))));
        assertEquals(map, roundTrip(map));

        var mixed = new LuaTable();
        mixed.rawset(1, ValueFactory.valueOf("one"));
        mixed.rawset(3, ValueFactory.valueOf("three"));
        mixed.rawset(ValueFactory.valueOf(true), ValueFactory.valueOf("yes"));
        assertEquals(MapValue.of(Map.of("1", Text.of("one"), "3", Text.of("three"), "true", Text.of("yes"))), VALUES.toValue(mixed));
    }

    @Test
    void aKeyedTableKeepsItsKeyTypes() throws Exception {
        var meta = new LuaTable();
        meta.rawset("__keyed", ValueFactory.valueOf(true));
        var table = new LuaTable();
        table.rawset(1, ValueFactory.valueOf("one"));
        table.rawset(2, ValueFactory.valueOf("two"));
        table.rawset("n", ValueFactory.valueOf(2));
        table.rawset(ValueFactory.valueOf(1.5), ValueFactory.valueOf(true));
        table.rawset(ValueFactory.valueOf(false), ValueFactory.valueOf("no"));
        table.rawset(new LuaTable(), ValueFactory.valueOf("left out"));
        table.setMetatable(null, meta);

        var value = assertInstanceOf(KeyedValue.class, VALUES.toValue(table));
        assertEquals(5, value.size());
        assertEquals(Text.of("one"), value.get(Int.of(1)));
        assertEquals(Int.of(2), value.get(Text.of("n")));
        assertEquals(Bool.TRUE, value.get(new Float(1.5)));
        assertEquals(Text.of("no"), value.get(Bool.FALSE));

        var back = (LuaTable) VALUES.toLua(value);
        assertEquals("one", back.rawget(1).toString());
        assertEquals("two", back.rawget(2).toString());
        assertEquals(2, back.rawget("n").toInteger());

        // A sequence stays a list, marked or not.
        var list = new LuaTable();
        list.rawset(1, ValueFactory.valueOf("a"));
        list.setMetatable(null, meta);
        assertEquals(ListValue.of(Text.of("a")), VALUES.toValue(list));
    }

    @Test
    void anEmptyTableIsAnEmptyMap() throws Exception {
        assertEquals(MapValue.EMPTY, VALUES.toValue(new LuaTable()));
    }

    @Test
    void recursiveTablesAreRefused() throws Exception {
        var table = new LuaTable();
        table.rawset("self", table);
        assertThrows(ScriptException.class, () -> VALUES.toValue(table));

        // The same table twice, not nested in itself, is fine.
        var shared = new LuaTable();
        var outer = new LuaTable();
        outer.rawset("a", shared);
        outer.rawset("b", shared);
        assertInstanceOf(MapValue.class, VALUES.toValue(outer));
    }

    @Test
    void handlesCrossAsTheirTables() throws Exception {
        var target = new Object();
        var table = new LuaTable();
        var values = new LuaValues(new LuaValues.Handles() {
            @Override
            public LuaValue toLua(Handle handle) {
                assertSame(target, handle.target());
                return table;
            }

            @Override
            public @Nullable Object target(LuaTable candidate) {
                return candidate == table ? target : null;
            }

            @Override
            public LuaValue function(IFunction function, @Nullable LuaTable owner) {
                throw new AssertionError("no functions here");
            }
        });
        assertSame(table, values.toLua(Handle.of(target)));
        assertEquals(Handle.of(target), values.toValue(table));
    }

    @Test
    void argumentErrorsReadAsCcs() {
        var error = assertThrows(ScriptException.class, () -> {
            throw dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError.type(
                dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError.Position.of(1, "mode"),
                java.util.List.of(ScriptValue.Type.STRING), ScriptValue.Type.NOTHING);
        }).getError();
        assertEquals("bad argument #2 to 'open' (string expected, got nil)", LuaBridge.message(error, "fs.open"));
    }
}
