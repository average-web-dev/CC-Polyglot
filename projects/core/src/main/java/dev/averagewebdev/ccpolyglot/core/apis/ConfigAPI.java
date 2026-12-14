// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.command.JsNumber;
import dev.averagewebdev.ccpolyglot.core.json.JsonException;
import dev.averagewebdev.ccpolyglot.core.json.JsonTree;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The engine-internal {@code internal/config} module: the checks of {@code config} (#69), shared by every language's
 * wrapper: names and keys, a schema's options, a value against its option, and the text the {@code config} program
 * reads as a value. The wrappers keep the files (through {@code storage}), the change events and a key's own
 * {@code validate} function. Plain computation, none blocks.
 * <p>
 * Options and values cross as JSON text, not as script values: the value model has no null and no empty list (null
 * and a missing value are both absent, an empty Lua table is no list), so a value {@code null} or {@code []} could not
 * be told from a missing one. An absent value is JavaScript's {@code undefined}.
 * <p>
 * The types are hand-written in {@code types/config.d.ts}, not generated.
 */
public class ConfigAPI implements IComputerAPI {
    private static final Pattern NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");
    private static final Pattern KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_-]*");
    private static final Set<String> TYPES = Set.of("string", "number", "boolean", "array", "object", "any");
    private static final Set<String> TRUE = Set.of("true", "yes", "on", "1");
    private static final Set<String> FALSE = Set.of("false", "no", "off", "0");

    @Override
    public String[] getNames() {
        return new String[]{ "internal/config" };
    }

    /**
     * Check the name of a configuration.
     *
     * @param name The name.
     * @throws ScriptException {@code ERR_CONFIG_INVALID} if it is not a letter followed by letters, digits, {@code _}
     *                         and {@code -}.
     */
    @ScriptFunction
    public final void checkName(String name) throws ScriptException {
        if (!NAME.matcher(name).matches()) throw invalid(name + ": invalid configuration name");
    }

    /**
     * Check the name of a key.
     *
     * @param path The key's path, for the message.
     * @param key  The key.
     * @throws ScriptException {@code ERR_CONFIG_INVALID} if it is not a letter or {@code _} followed by letters,
     *                         digits, {@code _} and {@code -}.
     */
    @ScriptFunction
    public final void checkKey(String path, String key) throws ScriptException {
        if (!KEY.matcher(key).matches() || key.equals("__proto__")) throw invalid(path + ": invalid key name");
    }

    /**
     * Check an option of a schema: a known type, and a default that fits it (the option's own {@code validate} is the
     * wrapper's).
     *
     * @param path   The key's path, for the messages.
     * @param option The option as JSON.
     * @throws ScriptException {@code ERR_CONFIG_INVALID} for an unknown type or an invalid default.
     */
    @ScriptFunction
    public final void checkOption(String path, String option) throws ScriptException {
        var parsed = parse(option);
        var type = parsed instanceof Map<?, ?> object ? object.get("type") : null;
        if (!(parsed instanceof Map<?, ?> map) || !(type instanceof String name) || !TYPES.contains(name)) {
            throw invalid(path + ": unknown type " + (type == null ? "undefined" : write(type)));
        }
        var bad = problem(map, map.get("default"));
        if (bad != null) throw invalid(path + ": invalid default: " + bad);
    }

    /**
     * Why a value does not fit an option (its own {@code validate} aside).
     *
     * @param option The option as JSON.
     * @param value  The value as JSON, or nothing for {@code undefined}.
     * @return What is wrong, or nothing if it fits.
     */
    @ScriptFunction
    public final Optional<String> problem(String option, Optional<String> value) {
        if (!(parse(option) instanceof Map<?, ?> map)) return Optional.of("unknown option");
        return Optional.ofNullable(problem(map, value.map(ConfigAPI::parse).orElse(null)));
    }

    /**
     * Read text as a value of a type, as the {@code config} program does with its argument: a string as it is, a
     * number as {@code Number(text)} reads it (finite), a boolean from {@code true} / {@code false} / {@code yes} /
     * {@code no} / {@code on} / {@code off} / {@code 1} / {@code 0}, everything else as JSON.
     *
     * @param path The key's path, for the messages.
     * @param type The option's type.
     * @param text The text.
     * @return The value as JSON.
     * @throws ScriptException {@code ERR_CONFIG_INVALID} if the text is not such a value.
     */
    @ScriptFunction
    public final String parse(String path, String type, String text) throws ScriptException {
        return switch (type) {
            case "string" -> write(text);
            case "number" -> {
                var number = JsNumber.trim(text).isEmpty() ? Double.NaN : JsNumber.parse(text);
                if (Double.isNaN(number) || Double.isInfinite(number)) {
                    throw invalid(path + ": expected a number, got " + write(text));
                }
                yield write(number);
            }
            case "boolean" -> {
                var lower = text.toLowerCase(Locale.ROOT);
                if (TRUE.contains(lower)) yield "true";
                if (FALSE.contains(lower)) yield "false";
                throw invalid(path + ": expected a boolean, got " + write(text));
            }
            default -> {
                if (!JsonTree.isJson(text)) throw invalid(path + ": expected JSON, got " + write(text));
                yield text;
            }
        };
    }

    /** Why {@code value} ({@code null}: undefined) does not fit {@code option}, or {@code null} if it does. */
    private static @Nullable String problem(Map<?, ?> option, @Nullable Object value) {
        if (value == null) return "must not be undefined";
        String error = null;
        var type = option.get("type") instanceof String name ? name : "any";
        switch (type) {
            case "string", "number", "boolean" -> {
                error = checkKind(value, type);
                if (error == null && type.equals("number")) {
                    var number = ((Number) value).doubleValue();
                    if (Boolean.TRUE.equals(option.get("integer")) && !JsNumber.isInteger(number)) {
                        error = "expected an integer";
                    } else if (option.get("min") instanceof Number min && number < min.doubleValue()) {
                        error = "must be at least " + JsNumber.toString(min.doubleValue());
                    } else if (option.get("max") instanceof Number max && number > max.doubleValue()) {
                        error = "must be at most " + JsNumber.toString(max.doubleValue());
                    }
                }
            }
            case "array" -> {
                if (!(value instanceof List<?> list)) {
                    error = "expected an array, got " + typeName(value);
                } else if (option.get("items") instanceof String items) {
                    for (var item : list) {
                        var bad = checkKind(item, items);
                        if (bad != null) {
                            error = "items: " + bad;
                            break;
                        }
                    }
                }
            }
            case "object" -> {
                if (!(value instanceof Map<?, ?> map)) {
                    error = "expected an object, got " + typeName(value);
                } else if (option.get("values") instanceof String values) {
                    for (var entry : map.entrySet()) {
                        var bad = checkKind(entry.getValue(), values);
                        if (bad != null) {
                            error = entry.getKey() + ": " + bad;
                            break;
                        }
                    }
                }
            }
            default -> {
            }
        }
        if (error == null && option.get("enum") instanceof List<?> allowed) {
            var text = write(value);
            if (allowed.stream().noneMatch(item -> write(item).equals(text))) {
                var choices = new StringBuilder();
                for (var item : allowed) {
                    if (!choices.isEmpty()) choices.append(", ");
                    choices.append(write(item));
                }
                error = "must be one of " + choices;
            }
        }
        return error;
    }

    private static @Nullable String checkKind(Object value, String kind) {
        var name = typeName(value);
        return name.equals(kind) ? null : "expected a " + kind + ", got " + name;
    }

    /** JavaScript's {@code typeof}, with {@code null} and {@code array} told apart. */
    private static String typeName(Object value) {
        return switch (value) {
            case String ignored -> "string";
            case Number ignored -> "number";
            case Boolean ignored -> "boolean";
            case List<?> ignored -> "array";
            case Map<?, ?> ignored -> "object";
            default -> "null";
        };
    }

    private static Object parse(String json) {
        try {
            return JsonTree.parse(json);
        } catch (JsonException e) {
            return JsonTree.NULL;
        }
    }

    private static String write(Object value) {
        try {
            return JsonTree.write(value);
        } catch (JsonException e) {
            return "null";
        }
    }

    private static ScriptException invalid(String message) {
        return new ScriptException(message, Map.of("code", "ERR_CONFIG_INVALID"));
    }
}
