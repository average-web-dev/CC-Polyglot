// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.graalvm.polyglot.Value;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Neutral argument errors ({@link dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError}) as Node words them:
 * {@code ERR_INVALID_ARG_TYPE}, {@code ERR_INVALID_ARG_VALUE} and {@code ERR_OUT_OF_RANGE}, with the same texts as the
 * ROM's {@code internal/errors}. "Received …" describes the JS value the call was given, found through the error's
 * {@code argument} and {@code path}. An error without a parameter name (raised by hand-parsed arguments) keeps its
 * neutral text, with the function's public name added. An error forwarded from another function
 * ({@link dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError#forwarded}) names that one and finds its values
 * from its {@code offset} on.
 */
final class GraalArgumentErrors {
    static final String INVALID_ARG_TYPE = "ERR_INVALID_ARG_TYPE";
    static final String INVALID_ARG_VALUE = "ERR_INVALID_ARG_VALUE";
    static final String OUT_OF_RANGE = "ERR_OUT_OF_RANGE";

    private static final List<String> TYPE_NAMES = List.of("string", "function", "number", "object", "boolean", "bigint", "symbol");
    private static final Pattern BAD_ARGUMENT = Pattern.compile("^bad argument #(\\d+)");
    private static final int MAX_STRING = 28;
    private static final int MAX_INSPECT = 128;

    /** The JS error class, code and message of an argument error. */
    record Rendered(String className, String code, String message) {
    }

    private GraalArgumentErrors() {
    }

    /**
     * Word {@code error} for a call of {@code function} with {@code arguments}.
     *
     * @return The JS error, or {@code null} if this is no argument error (or it has a code of its own).
     */
    static @Nullable Rendered render(ScriptError error, String function, Value @Nullable [] arguments) {
        if (error.code() != null) return null;
        String code, className;
        switch (error.kind()) {
            case ARGUMENT_TYPE -> {
                code = INVALID_ARG_TYPE;
                className = "TypeError";
            }
            case ARGUMENT_VALUE -> {
                code = INVALID_ARG_VALUE;
                className = "TypeError";
            }
            case ARGUMENT_RANGE -> {
                code = OUT_OF_RANGE;
                className = "RangeError";
            }
            default -> {
                return null;
            }
        }

        var fields = error.fields();
        // Arguments forwarded to another function (a device method through peripheral.call): its name, and its
        // arguments from that offset of the call on.
        if (fields.get("function") instanceof Text(var forwardedTo)) function = forwardedTo;
        if (!(fields.get("name") instanceof Text(var name))) {
            var matcher = BAD_ARGUMENT.matcher(error.message());
            var message = matcher.find()
                ? matcher.replaceFirst("bad argument #$1 to '" + java.util.regex.Matcher.quoteReplacement(function) + "'")
                : error.message();
            return new Rendered(className, code, message);
        }

        var value = received(fields, arguments);
        var message = switch (error.kind()) {
            case ARGUMENT_TYPE -> "The " + describeName(name) + " must be " + expected(fields.get("expected")) + ". Received " + describe(value);
            case ARGUMENT_VALUE -> "The " + (name.indexOf('.') >= 0 ? "property" : "argument") + " '" + name + "' " +
                text(fields.get("reason"), "is invalid") + ". Received " + inspectShort(value);
            default -> "The value of \"" + name + "\" is out of range. It must be " + range(fields) + ". Received " + received(value);
        };
        return new Rendered(className, code, message);
    }

    /** The value at the error's position, or {@code null} for {@code undefined}. */
    private static @Nullable Value received(java.util.Map<String, ScriptValue> fields, Value @Nullable [] arguments) {
        if (arguments == null || !(fields.get("argument") instanceof Int(var index))) return null;
        if (fields.get("offset") instanceof Int(var offset)) index += offset;
        if (index < 0 || index >= arguments.length) return null;
        var value = arguments[(int) index];
        if (fields.get("path") instanceof ListValue path) {
            for (var key : path.items()) {
                if (value == null || value.isNull()) return null;
                if (key instanceof Int(var item)) {
                    value = value.hasArrayElements() && item < value.getArraySize() ? value.getArrayElement(item) : null;
                } else if (key instanceof Text(var member)) {
                    value = value.hasMembers() ? value.getMember(member) : null;
                }
            }
        }
        return value;
    }

    private static String text(@Nullable ScriptValue value, String fallback) {
        return value instanceof Text(var text) ? text : fallback;
    }

    /** {@code "name" argument}, or {@code "options.x" property} for a name with a dot. */
    private static String describeName(String name) {
        return "\"" + name + "\" " + (name.indexOf('.') >= 0 ? "property" : "argument");
    }

    /** "of type string or an instance of Object" for the neutral types {@code [string, map]}. */
    private static String expected(@Nullable ScriptValue expected) {
        var types = new ArrayList<String>();
        var instances = new ArrayList<String>();
        if (expected instanceof ListValue list) {
            for (var item : list.items()) {
                if (!(item instanceof Text(var type))) continue;
                switch (type) {
                    case "map" -> instances.add("Object");
                    case "list" -> instances.add("Array");
                    case "bytes" -> instances.add("Uint8Array");
                    case "nothing" -> {
                    }
                    default -> {
                        if (TYPE_NAMES.contains(type) && !types.contains(type)) types.add(type);
                    }
                }
            }
        }
        // 'object' goes last, as in Node ("of type string or object").
        if (types.remove("object")) types.add("object");
        var parts = new ArrayList<String>();
        if (!types.isEmpty()) parts.add((types.size() > 1 ? "one of type " : "of type ") + formatList(types));
        if (!instances.isEmpty()) parts.add("an instance of " + formatList(instances));
        return parts.isEmpty() ? "of another type" : String.join(" or ", parts);
    }

    /** "a", "a or b", "a, b, or c". */
    private static String formatList(List<String> list) {
        if (list.size() <= 2) return String.join(" or ", list);
        return String.join(", ", list.subList(0, list.size() - 1)) + ", or " + list.getLast();
    }

    private static String range(java.util.Map<String, ScriptValue> fields) {
        if (fields.containsKey("integer")) return "an integer";
        var min = fields.get("min");
        var max = fields.get("max");
        if (min != null && max != null) return ">= " + number(min) + " && <= " + number(max);
        if (min != null) return ">= " + number(min);
        return max != null ? "<= " + number(max) : "a finite number";
    }

    private static String number(ScriptValue value) {
        return switch (value) {
            case Int(var n) -> Long.toString(n);
            case dev.averagewebdev.ccpolyglot.api.scripting.value.Float(var d) -> jsNumber(d);
            default -> value.toString();
        };
    }

    // ── Describing JS values (internal/errors' describeValue, inspect) ───────────────

    private static boolean isUndefined(Value value) {
        return value.isNull() && "undefined".equals(value.toString());
    }

    /** What a value is, as Node's type errors say it: {@code type number (5)}, {@code an instance of Map}, {@code null}. */
    static String describe(@Nullable Value value) {
        if (value == null || isUndefined(value)) return "undefined";
        if (value.isNull()) return "null";
        if (value.isBoolean()) return "type boolean (" + value.asBoolean() + ")";
        if (value.isNumber()) return "type number (" + jsNumber(value) + ")";
        if (value.isString()) {
            var string = value.asString();
            if (string.length() > MAX_STRING) string = string.substring(0, MAX_STRING - 3) + "...";
            return string.indexOf('\'') >= 0 ? "type string (" + json(string) + ")" : "type string ('" + string + "')";
        }
        if (value.canExecute()) {
            var name = value.getMember("name");
            return "function " + (name != null && name.isString() ? name.asString() : "");
        }
        var constructorName = constructorName(value);
        if (constructorName != null) return "an instance of " + constructorName;
        return value.toString();
    }

    private static @Nullable String constructorName(Value value) {
        try {
            if (!value.hasMembers()) return null;
            var constructor = value.getMember("constructor");
            if (constructor == null || constructor.isNull() || !constructor.hasMembers()) return null;
            var name = constructor.getMember("name");
            return name != null && name.isString() && !name.asString().isEmpty() ? name.asString() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A value for "Received …" of a value error: {@code 'foo'}, {@code 5}, … cut off at 128 characters. */
    private static String inspectShort(@Nullable Value value) {
        var text = inspect(value);
        return text.length() > MAX_INSPECT ? text.substring(0, MAX_INSPECT) + "..." : text;
    }

    /** A value for "Received …" of a range error: large integers with separators, as Node prints them. */
    private static String received(@Nullable Value value) {
        if (value != null && value.isNumber() && value.fitsInLong() && Math.abs(value.asDouble()) > 0x1p32) {
            return separated(Long.toString(value.asLong()));
        }
        return inspect(value);
    }

    private static String inspect(@Nullable Value value) {
        if (value == null || isUndefined(value)) return "undefined";
        if (value.isNull()) return "null";
        if (value.isBoolean()) return Boolean.toString(value.asBoolean());
        if (value.isNumber()) return jsNumber(value);
        if (value.isString()) {
            var string = value.asString();
            return string.indexOf('\'') >= 0 && string.indexOf('"') < 0 ? json(string) : "'" + string.replace("\\", "\\\\").replace("'", "\\'") + "'";
        }
        if (value.canExecute()) return "[Function: " + describe(value).substring("function ".length()) + "]";
        return describe(value);
    }

    private static String jsNumber(Value value) {
        if (value.fitsInLong()) return Long.toString(value.asLong());
        return jsNumber(value.asDouble());
    }

    private static String jsNumber(double value) {
        if (value == 0 && Double.doubleToRawLongBits(value) != 0) return "-0";
        if (Double.isNaN(value)) return "NaN";
        if (Double.isInfinite(value)) return value > 0 ? "Infinity" : "-Infinity";
        if (value == Math.rint(value) && Math.abs(value) < 1e21) return Long.toString((long) value);
        return Double.toString(value);
    }

    /** 1_000_000_000 style. */
    private static String separated(String digits) {
        var start = digits.startsWith("-") ? 1 : 0;
        var out = new StringBuilder();
        var i = digits.length();
        for (; i >= start + 4; i -= 3) out.insert(0, "_" + digits.substring(i - 3, i));
        return digits.substring(0, i) + out;
    }

    private static String json(String string) {
        var out = new StringBuilder("\"");
        for (var i = 0; i < string.length(); i++) {
            var c = string.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c)); else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }
}
