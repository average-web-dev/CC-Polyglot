// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.Event;
import dev.averagewebdev.ccpolyglot.api.scripting.Events;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptTask;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShape;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShift;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import dev.averagewebdev.ccpolyglot.core.methods.ValueArguments;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link Index @Index}: natives count from 0, a language with another base (Lua, from 1) has its arguments shifted down
 * and its results up; a number without the marker is never shifted.
 */
class IndexShiftTest {
    private static final MethodSupplierImpl<ApiMethod> GENERATOR = (MethodSupplierImpl<ApiMethod>) ApiMethodSupplier.create(List.of());

    private static final IContext CONTEXT = new IContext() {
        @Override
        public long issueMainThreadTask(ScriptTask task) {
            return 0;
        }
    };

    public record Cursor(@Index int x, @Index int y, int width) {
    }

    public static class Slots {
        @Nullable Object last;

        @ScriptFunction
        public final void select(@Index @IntegerValued @Range(min = 0, max = 15) int slot) {
            last = slot;
        }

        @ScriptFunction
        public final void count(int amount) {
            last = amount;
        }

        @ScriptFunction
        public final void maybe(@Index Optional<Integer> slot) {
            last = slot;
        }

        @ScriptFunction
        public final @Index int selected() {
            return 3;
        }

        @ScriptFunction
        public final Map<@Index Integer, String> list() {
            var map = new LinkedHashMap<Integer, String>();
            map.put(0, "dirt");
            map.put(4, "stone");
            return map;
        }

        @ScriptFunction
        public final List<@Index Integer> empty() {
            return List.of(0, 2);
        }

        @ScriptFunction
        public final Cursor cursor() {
            return new Cursor(0, 1, 40);
        }
    }

    @Event("index_test")
    public record Touched(String side, @Index int x, int count) {
    }

    private static Object call(Slots target, String name, int base, ScriptValue... values) throws ScriptException {
        var method = GENERATOR.getMethods(Slots.class).stream().filter(x -> x.name().equals(name)).map(NamedMethod::method).findFirst().orElseThrow();
        var types = new String[values.length];
        java.util.Arrays.fill(types, "number");
        var result = method.apply(target, CONTEXT, new ValueArguments(values, types, null, base));
        var out = result.getResult();
        return out == null || out.length == 0 ? MethodResult.of() : ScriptValue.from(out[0]);
    }

    @Test
    void arguments_are_shifted_to_zero() throws ScriptException {
        var slots = new Slots();
        call(slots, "select", 1, Int.of(1));
        assertEquals(0, slots.last, "Lua's first slot is Java's 0");
        call(slots, "select", 0, Int.of(1));
        assertEquals(1, slots.last, "JS counts from 0 already");
        call(slots, "count", 1, Int.of(5));
        assertEquals(5, slots.last, "a number without @Index stays");
        call(slots, "maybe", 1, Int.of(2));
        assertEquals(Optional.of(1), slots.last);
    }

    @Test
    void results_are_shifted_to_the_base() throws ScriptException {
        var slots = new Slots();
        assertEquals(Int.of(4), call(slots, "selected", 1));
        assertEquals(Int.of(3), call(slots, "selected", 0));

        var map = assertInstanceOf(KeyedValue.class, call(slots, "list", 1));
        assertEquals(List.of(Int.of(1), Int.of(5)), List.copyOf(map.entries().keySet()));
        assertEquals(ListValue.of(Int.of(1), Int.of(3)), call(slots, "empty", 1));

        var cursor = assertInstanceOf(MapValue.class, call(slots, "cursor", 1));
        assertEquals(Int.of(1), cursor.get("x"));
        assertEquals(Int.of(2), cursor.get("y"));
        assertEquals(Int.of(40), cursor.get("width"), "a field without @Index stays");
    }

    @Test
    void range_errors_of_an_index_say_so() {
        var e = assertThrows(ScriptException.class, () -> call(new Slots(), "select", 1, Int.of(17)));
        var error = e.getError();
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, error.kind());
        assertEquals(Bool.of(true), error.fields().get("index"), "the binding shows the bounds in its own count");
        assertEquals(ScriptValue.number(15), error.fields().get("max"), "the bounds are Java's");
    }

    @Test
    void event_arguments_have_positions() {
        Events.register(Touched.class);
        var shape = IndexShape.ofEvent("index_test");
        assertNotNull(shape);
        assertEquals(ListValue.of(Text.of("top"), Int.of(1), Int.of(7)), shape.shift(ListValue.of(Text.of("top"), Int.of(0), Int.of(7)), 1));
        assertNull(IndexShape.ofEvent("no_such_event"));

        var arguments = ListValue.of(Text.of("top"), Int.of(0), Int.of(7));
        assertEquals(ListValue.of(Text.of("top"), Int.of(1), Int.of(7)), IndexShift.event("index_test", arguments, 1));
        assertSame(arguments, IndexShift.event("index_test", arguments, 0), "nothing happens for base 0");
        assertSame(arguments, IndexShift.event("no_such_event", arguments, 1));
    }

    @Test
    void range_errors_of_an_index_are_shown_in_the_base() {
        var e = assertThrows(ScriptException.class, () -> call(new Slots(), "select", 1, Int.of(17)));
        var shifted = IndexShift.rangeError(e.getError(), 1);
        assertEquals(ScriptValue.number(1), shifted.fields().get("min"));
        assertEquals(ScriptValue.number(16), shifted.fields().get("max"));
        assertTrue(shifted.message().endsWith("(must be >= 1 and <= 16)"), shifted.message());
        assertSame(e.getError(), IndexShift.rangeError(e.getError(), 0));

        var plain = ArgumentError.range(new ArgumentError.Position(0, null, List.of()), 0, 15, false).getError();
        assertSame(plain, IndexShift.rangeError(plain, 1), "a range error of a plain number stays");
    }
}
