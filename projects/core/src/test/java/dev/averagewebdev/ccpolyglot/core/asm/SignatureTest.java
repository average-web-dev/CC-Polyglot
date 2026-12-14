// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.MaxLength;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.NonEmpty;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.NamedMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static dev.averagewebdev.ccpolyglot.core.asm.GeneratorTest.apply;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Declared signatures (#82): overloads of one script name, union parameters, {@link Skippable} parameters, varargs as
 * rest, constraint annotations, and the neutral argument errors they raise.
 */
class SignatureTest {
    private static final MethodSupplierImpl<ApiMethod> GENERATOR = (MethodSupplierImpl<ApiMethod>) ApiMethodSupplier.create(List.of());

    private static List<NamedMethod<ApiMethod>> methods(Class<?> type) {
        return GENERATOR.getMethods(type);
    }

    private static @Nullable Object call(Object target, String name, @Nullable Object... args) throws ScriptException {
        var result = apply(methods(target.getClass()), target, name, args).getResult();
        return result == null || result.length == 0 ? null : result[0];
    }

    private static ScriptError fail(Object target, String name, @Nullable Object... args) {
        return assertThrows(ScriptException.class, () -> call(target, name, args)).getError();
    }

    private static List<String> names(ScriptValue list) {
        return ((ListValue) list).items().stream().map(v -> ((Text) v).value()).toList();
    }

    public static final class Overloads {
        @ScriptFunction
        public final String pick(String text) {
            return "string " + text;
        }

        @ScriptFunction
        public final String pick(double number) {
            return "number " + number;
        }

        @ScriptFunction
        public final String pick(String text, double number) {
            return "both " + text + number;
        }
    }

    @Test
    void overloads_dispatch_on_the_arguments() throws ScriptException {
        var target = new Overloads();
        assertEquals(1, methods(Overloads.class).size());
        assertEquals("string a", call(target, "pick", "a"));
        assertEquals("number 2.0", call(target, "pick", 2));
        assertEquals("both a3.0", call(target, "pick", "a", 3));

        var error = fail(target, "pick", true);
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals(Text.of("boolean"), error.fields().get("actual"));
    }

    /** Overloads under the method's own name and an explicit one, taking one parameter of one name. */
    public static final class Aliased {
        @ScriptFunction
        public final String label(String value) {
            return "text " + value;
        }

        @ScriptFunction("label")
        public final String labelNumber(double value) {
            return "number " + value;
        }
    }

    @Test
    void overloads_by_method_and_explicit_name_are_one_function() throws ScriptException {
        var target = new Aliased();
        assertEquals(List.of("label"), methods(Aliased.class).stream().map(NamedMethod::name).toList());
        assertEquals("text a", call(target, "label", "a"));
        assertEquals("number 2.0", call(target, "label", 2));

        // Every overload stops at "value": the error expects what any of them takes there.
        var error = fail(target, "label", true);
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals(Text.of("value"), error.fields().get("name"));
        assertEquals(java.util.Set.of("number", "string"), java.util.Set.copyOf(names(error.fields().get("expected"))));
        assertEquals(Text.of("boolean"), error.fields().get("actual"));
    }

    public static final class Ambiguous {
        @ScriptFunction("go")
        public final void goNumber(String text, Optional<Double> number) {
        }

        @ScriptFunction("go")
        public final void goText(String text, Optional<String> other) {
        }

        @ScriptFunction
        public final void fine() {
        }
    }

    @Test
    void ambiguous_overloads_are_refused() {
        assertEquals(List.of("fine"), methods(Ambiguous.class).stream().map(NamedMethod::name).toList());
    }

    public sealed interface Choice permits Name, Options {
    }

    @Wraps
    public record Name(@OneOf({ "x", "y" }) String name) implements Choice {
    }

    @ScriptOptions
    public record Options(@Nullable Boolean flag, @Range(min = 1) @Nullable Double size) implements Choice {
    }

    public static final class Unions {
        @ScriptFunction
        public final String choose(Optional<Choice> choice) {
            return choice.map(c -> switch (c) {
                case Name(var name) -> "name " + name;
                case Options(var flag, var size) -> "options " + flag + " " + size;
            }).orElse("none");
        }

        @ScriptFunction
        public final String record(Options options) {
            return "flag " + options.flag();
        }
    }

    @Test
    void unions_pick_the_variant_by_type() throws ScriptException {
        var target = new Unions();
        assertEquals("name x", call(target, "choose", "x"));
        assertEquals("options true null", call(target, "choose", Map.of("flag", true)));
        assertEquals("none", call(target, "choose"));

        var error = fail(target, "choose", 5);
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals(Text.of("choice"), error.fields().get("name"));
        assertEquals(Int.of(0), error.fields().get("argument"));
        assertEquals(List.of("string", "map"), names(error.fields().get("expected")));
        assertEquals(Text.of("number"), error.fields().get("actual"));

        var value = fail(target, "choose", "z");
        assertEquals(ScriptError.Kind.ARGUMENT_VALUE, value.kind());
        assertEquals(Text.of("must be one of: 'x', 'y'"), value.fields().get("reason"));

        var field = fail(target, "choose", Map.of("flag", "yes"));
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, field.kind());
        assertEquals(Text.of("choice.flag"), field.fields().get("name"));
        assertEquals(List.of("flag"), ((ListValue) field.fields().get("path")).items().stream().map(v -> ((Text) v).value()).toList());

        var range = fail(target, "choose", Map.of("size", 0));
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, range.kind());
        assertEquals(Int.of(1), range.fields().get("min"));
    }

    @ScriptOptions
    public record Upload(String url, @Nullable Choice body) {
    }

    public static final class Uploads {
        @ScriptFunction
        public final String upload(Upload upload) {
            return upload.url() + " " + upload.body();
        }
    }

    @Test
    void record_components_may_be_unions() throws ScriptException {
        var target = new Uploads();
        assertEquals("u Name[name=x]", call(target, "upload", Map.of("url", "u", "body", "x")));
        assertEquals("u null", call(target, "upload", Map.of("url", "u")));

        var error = fail(target, "upload", Map.of("url", "u", "body", 5));
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals(Text.of("upload.body"), error.fields().get("name"));
        assertEquals(List.of("string", "map"), names(error.fields().get("expected")));

        var value = fail(target, "upload", Map.of("url", "u", "body", "z"));
        assertEquals(ScriptError.Kind.ARGUMENT_VALUE, value.kind());
        assertEquals(Text.of("upload.body"), value.fields().get("name"));
    }

    @Test
    void record_parameters_name_their_fields() {
        var error = fail(new Unions(), "record", Map.of("flag", 1));
        assertEquals(Text.of("options.flag"), error.fields().get("name"));
        assertEquals(List.of("boolean"), names(error.fields().get("expected")));
    }

    public static final class Skipping {
        @ScriptFunction
        public final String write(String path, @Skippable Optional<Double> mode, String data) {
            return path + ":" + mode.map(String::valueOf).orElse("-") + ":" + data;
        }
    }

    @Test
    void skippable_parameters_may_be_left_out() throws ScriptException {
        var target = new Skipping();
        assertEquals("p:-:d", call(target, "write", "p", "d"));
        assertEquals("p:3.0:d", call(target, "write", "p", 3, "d"));
        assertEquals("p:-:d", call(target, "write", "p", null, "d"));

        var error = fail(target, "write", "p", true, "d");
        assertEquals(Text.of("mode"), error.fields().get("name"));
        assertEquals(List.of("number"), names(error.fields().get("expected")));

        // Nothing after the path: the mode is absent, and so is the data after it.
        var missing = fail(target, "write", "p");
        assertEquals(Text.of("data"), missing.fields().get("name"));
        assertEquals(Int.of(2), missing.fields().get("argument"));
    }

    public static final class Lists {
        @ScriptFunction
        public final String join(List<String> words, Optional<List<Integer>> counts) {
            return String.join(",", words) + counts.map(c -> ":" + c.stream().mapToInt(Integer::intValue).sum()).orElse("");
        }

        @ScriptFunction
        public final int count(List<?> items) {
            return items.size();
        }
    }

    @Test
    void list_parameters_convert_their_items() throws ScriptException {
        var target = new Lists();
        assertEquals("a,b", call(target, "join", List.of("a", "b")));
        assertEquals("a:6", call(target, "join", List.of("a"), List.of(1, 2.0, 3L)));
        // An empty table of a language without arrays is an empty list.
        assertEquals(":0", call(target, "join", Map.of(), Map.of()));
        assertEquals(0, call(target, "count", Map.of()));

        var error = fail(target, "join", List.of("a", 2));
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, error.kind());
        assertEquals(Text.of("words[1]"), error.fields().get("name"));
        assertEquals(List.of("string"), names(error.fields().get("expected")));

        var count = fail(target, "join", List.of(), List.of(1, "x"));
        assertEquals(Text.of("counts[1]"), count.fields().get("name"));
        assertEquals(List.of("number"), names(count.fields().get("expected")));

        var notList = fail(target, "join", "a");
        assertEquals(ScriptError.Kind.ARGUMENT_TYPE, notList.kind());
    }

    public static final class Rest {
        @ScriptFunction
        public final String sum(String label, @Range(min = 0) double... values) {
            return label + Arrays.stream(values).sum();
        }
    }

    @Test
    void varargs_are_the_rest_of_the_arguments() throws ScriptException {
        var target = new Rest();
        assertEquals("a6.0", call(target, "sum", "a", 1, 2, 3));
        assertEquals("a0.0", call(target, "sum", "a"));

        var error = fail(target, "sum", "a", 1, "x");
        assertEquals(Text.of("values[1]"), error.fields().get("name"));
        assertEquals(Int.of(2), error.fields().get("argument"));

        var range = fail(target, "sum", "a", -1);
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, range.kind());
        assertEquals(Text.of("values[0]"), range.fields().get("name"));
    }

    public static final class Constrained {
        @ScriptFunction
        public final int count(@IntegerValued @Range(min = 0, max = 10) int count) {
            return count;
        }

        @ScriptFunction
        public final String mode(@OneOf(value = { "read", "write" }, ignoreCase = true) String mode) {
            return mode;
        }

        @ScriptFunction
        public final int items(@NonEmpty @MaxLength(2) List<?> items) {
            return items.size();
        }

        @ScriptFunction
        public final String text(@NonEmpty @MaxLength(3) Optional<String> text) {
            return text.orElse("-");
        }

        @ScriptFunction
        public final double finite(@Range Optional<Double> value) {
            return value.orElse(-1.0);
        }

        @ScriptFunction
        public final double positive(@Range(min = 0) double value) {
            return value;
        }
    }

    @Test
    void constraints_check_the_values() throws ScriptException {
        var target = new Constrained();
        assertEquals(10, call(target, "count", 10));
        var range = fail(target, "count", 11);
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, range.kind());
        assertEquals(Int.of(0), range.fields().get("min"));
        assertEquals(Int.of(10), range.fields().get("max"));
        var integer = fail(target, "count", 1.5);
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, integer.kind());
        assertTrue(integer.fields().containsKey("integer"));

        assertEquals("WRITE", call(target, "mode", "WRITE"));
        assertEquals(Text.of("must be one of: 'read', 'write'"), fail(target, "mode", "x").fields().get("reason"));

        assertEquals(2, call(target, "items", List.of(1, 2)));
        assertEquals(Text.of("must not be empty"), fail(target, "items", List.of()).fields().get("reason"));
        assertEquals(Text.of("must have at most 2 items"), fail(target, "items", List.of(1, 2, 3)).fields().get("reason"));

        assertEquals("-", call(target, "text"));
        assertEquals(Text.of("must be a non-empty string"), fail(target, "text", "").fields().get("reason"));
        assertEquals(Text.of("must be at most 3 characters long"), fail(target, "text", "abcd").fields().get("reason"));

        // @Range is a finite number, with or without bounds.
        assertEquals(-2.5, call(target, "finite", -2.5));
        assertEquals(-1.0, call(target, "finite"));
        for (var value : List.of(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            var notFinite = fail(target, "finite", value);
            assertEquals(ScriptError.Kind.ARGUMENT_RANGE, notFinite.kind());
            assertEquals("bad argument #1 'value' (must be a finite number)", notFinite.message());
            assertFalse(notFinite.fields().containsKey("min"));
        }
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, fail(target, "positive", Double.POSITIVE_INFINITY).kind());
        assertEquals(ScriptError.Kind.ARGUMENT_RANGE, fail(target, "positive", Double.NaN).kind());
    }

    public enum Colour { RED, GREEN }

    public static final class Enums {
        @ScriptFunction
        public final String colour(Colour colour) {
            return colour.name();
        }
    }

    @Test
    void enum_errors_list_the_values() {
        var error = fail(new Enums(), "colour", "blue");
        assertEquals(ScriptError.Kind.ARGUMENT_VALUE, error.kind());
        assertEquals(Text.of("colour"), error.fields().get("name"));
        assertEquals(Text.of("must be one of: 'red', 'green'"), error.fields().get("reason"));
    }
}
