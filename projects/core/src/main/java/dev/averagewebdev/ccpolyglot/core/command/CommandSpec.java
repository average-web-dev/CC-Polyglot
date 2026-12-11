// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A command line's definition (util.defineCommand), read from the data a language's wrapper sends.
 * <p>
 * The data is the definition as plain values. What plain data cannot hold is a marker, a map with a {@code $kind}
 * key: {@code {$kind: "function", slot: n}} for a function (the wrapper keeps it under that slot: {@code validate}
 * and {@code complete} are called through it), {@code {$kind: "null"}} for the language's null,
 * {@code {$kind: "command", spec: …}} for a command made by defineCommand (a subcommand) and {@code {$kind: "other"}}
 * for any other object. A definition that is wrong is reported as a {@link DefinitionError}, which the wrapper raises
 * in its language's words.
 *
 * @param description The description, if any.
 * @param options     The options by name, in the definition's order, with the built-in {@code help} last.
 * @param userOptions Whether the definition has options of its own (the usage then shows {@code [options]}).
 * @param autoHelp    Whether {@code help} is the built-in option (a definition may define its own).
 * @param positionals The positionals.
 * @param subcommands The subcommands by name, or null for none.
 * @param examples    Example command lines.
 */
public record CommandSpec(
    @Nullable String description, Map<String, ValueSpec> options, boolean userOptions, boolean autoHelp,
    List<ValueSpec> positionals, @Nullable Map<String, CommandSpec> subcommands, List<String> examples
) {
    public static final String TYPE_STRING = "string";
    public static final String TYPE_BOOLEAN = "boolean";
    public static final String TYPE_NUMBER = "number";
    public static final String TYPE_INTEGER = "integer";

    /** The completions every language provides itself (they need its file system, PATH and devices). */
    public static final List<String> BUILTIN_KINDS = List.of("file", "directory", "program", "device");

    private static final List<String> TYPES = List.of(TYPE_STRING, TYPE_BOOLEAN, TYPE_NUMBER, TYPE_INTEGER);
    private static final String KIND = "$kind";
    private static final String HELP = "help";

    /**
     * An option or positional.
     *
     * @param name         Its name (an option's long name).
     * @param type         {@code string}, {@code boolean}, {@code number}, {@code integer}, or null.
     * @param shortName    An option's short name, or null.
     * @param multiple     Whether an option may be given more than once (its value is a list).
     * @param defaultValue An option's default, or null.
     * @param choices      The allowed values, or null.
     * @param min          The smallest allowed number, or null.
     * @param max          The largest allowed number, or null.
     * @param description  The description, or null.
     * @param placeholder  The name of the value in the help, or null.
     * @param completeKind A built-in completion, or null.
     * @param completeSlot The slot of the completion function, or -1.
     * @param validateSlot The slot of the validation function, or -1.
     * @param required     Whether a positional is required.
     * @param variadic     Whether a positional takes the rest.
     * @param passthrough  Whether a variadic positional takes the rest as it is, options included.
     */
    public record ValueSpec(
        String name, @Nullable String type, @Nullable String shortName, boolean multiple,
        @Nullable ScriptValue defaultValue, @Nullable List<ScriptValue> choices, @Nullable Double min,
        @Nullable Double max, @Nullable String description, @Nullable String placeholder,
        @Nullable String completeKind, int completeSlot, int validateSlot, boolean required, boolean variadic,
        boolean passthrough
    ) {
        /** Whether it takes a value (every type but boolean; choices make a string option). */
        public boolean takesValue() {
            return choices != null || (type != null && !type.equals(TYPE_BOOLEAN));
        }

        public boolean numeric() {
            return TYPE_NUMBER.equals(type) || TYPE_INTEGER.equals(type);
        }

        /** The choices as text, as JavaScript's {@code String()} shows them. */
        public List<String> choiceTexts() {
            if (choices == null) return List.of();
            var out = new ArrayList<String>(choices.size());
            for (var choice : choices) out.add(display(choice));
            return out;
        }
    }

    /**
     * A definition that is wrong.
     *
     * @param path     The keys from the definition to the wrong value (text and list indices).
     * @param where    The path as the message names it ({@code definition.options.x.type}).
     * @param kind     {@code type} (a value of the wrong type) or {@code value} (a wrong value).
     * @param expected For {@code type}: {@code object}, {@code list}, {@code string} or {@code command}.
     * @param reason   For {@code value}: why ({@code must be a single character}).
     * @param value    The value the message names, if not the one at {@code path}.
     */
    public record DefinitionError(
        List<Object> path, String where, String kind, @Nullable String expected, @Nullable String reason,
        @Nullable ScriptValue value
    ) {
    }

    /** A definition that is wrong. */
    public static final class DefinitionException extends Exception {
        private static final long serialVersionUID = 1L;
        private final transient DefinitionError error;

        DefinitionException(DefinitionError error) {
            super(error.where(), null, false, false);
            this.error = error;
        }

        public DefinitionError error() {
            return error;
        }
    }

    /** Read and check a definition. */
    public static CommandSpec read(ScriptValue data) throws DefinitionException {
        return read(data, false);
    }

    /**
     * Read and check a definition.
     *
     * @param tables Whether the definition comes from a language whose tables are lists and maps at once and have no
     *               order (Lua): the options and subcommands then go by name, and an empty table is an empty list
     *               where a list is expected.
     */
    public static CommandSpec read(ScriptValue data, boolean tables) throws DefinitionException {
        return new Reader(tables).command(data, new ArrayList<>(), "definition");
    }

    // ── Values as JavaScript sees them ──────────────────────────────────────────

    /** The marker kind of a value ({@code function}, {@code null}, {@code command}, {@code other}), or null. */
    static @Nullable String marker(@Nullable ScriptValue value) {
        return value instanceof MapValue map && map.get(KIND) instanceof Text kind ? kind.value() : null;
    }

    private static boolean isNull(@Nullable ScriptValue value) {
        return "null".equals(marker(value));
    }

    /** {@code typeof value === 'object' && value !== null}. */
    private static boolean isObject(@Nullable ScriptValue value) {
        if (value instanceof ListValue || value instanceof Bytes || value instanceof Handle) return true;
        if (!(value instanceof MapValue)) return false;
        var kind = marker(value);
        return kind == null || kind.equals("command") || kind.equals("other");
    }

    /** A property of a plain object (undefined, as null, for anything else). */
    private static @Nullable ScriptValue field(@Nullable ScriptValue value, String key) {
        return value instanceof MapValue map && marker(value) == null ? map.get(key) : null;
    }

    /** {@code value ?? fallback}: undefined and null are missing. */
    private static @Nullable ScriptValue orMissing(@Nullable ScriptValue value) {
        return value == null || isNull(value) || value instanceof Absent ? null : value;
    }

    /** JavaScript's truthiness. */
    static boolean truthy(@Nullable ScriptValue value) {
        return switch (value) {
            case null -> false;
            case Absent ignored -> false;
            case Bool bool -> bool.value();
            case Int number -> number.value() != 0;
            case Float number -> number.value() != 0 && !Double.isNaN(number.value());
            case Text text -> !text.value().isEmpty();
            default -> !isNull(value);
        };
    }

    /** JavaScript's {@code String(value)}, for values of a definition shown in the help and messages. */
    public static String display(@Nullable ScriptValue value) {
        return switch (value) {
            case null -> "undefined";
            case Absent ignored -> "null";
            case Text text -> text.value();
            case Int number -> Long.toString(number.value());
            case Float number -> JsNumber.toString(number.value());
            case Bool bool -> Boolean.toString(bool.value());
            case ListValue list -> join(list.items(), ",");
            case Callable ignored -> "function";
            default -> {
                var kind = marker(value);
                yield kind == null || kind.equals("command") || kind.equals("other") ? "[object Object]"
                    : kind.equals("null") ? "null" : "function";
            }
        };
    }

    /** {@code list.join(separator)}: null and undefined items are empty. */
    public static String join(List<ScriptValue> items, String separator) {
        var out = new StringBuilder();
        for (var i = 0; i < items.size(); i++) {
            if (i > 0) out.append(separator);
            var item = items.get(i);
            if (!(item instanceof Absent) && !isNull(item)) out.append(display(item));
        }
        return out.toString();
    }

    private static @Nullable String text(@Nullable ScriptValue value) {
        var present = orMissing(value);
        return present == null ? null : display(present);
    }

    private static @Nullable Double number(@Nullable ScriptValue value) {
        return switch (value) {
            case Int number -> (double) number.value();
            case Float number -> number.value();
            case null, default -> null;
        };
    }

    /** An empty object is an empty list: a Lua table without entries could be either. */
    public static @Nullable ScriptValue asList(@Nullable ScriptValue value) {
        return value instanceof MapValue map && map.isEmpty() ? ListValue.EMPTY : value;
    }

    private static int slot(@Nullable ScriptValue value) {
        return value instanceof MapValue map && "function".equals(marker(map)) && map.get("slot") instanceof Int slot
            ? (int) slot.value() : -1;
    }

    // ── Reading ─────────────────────────────────────────────────────────────────

    private static final class Reader {
        private final boolean tables;

        Reader(boolean tables) {
            this.tables = tables;
        }

        /** With {@link #tables}, an empty table where a list is expected. */
        private @Nullable ScriptValue list(@Nullable ScriptValue value) {
            return tables ? asList(value) : value;
        }

        private DefinitionException typeError(List<Object> path, String where, String expected) {
            return new DefinitionException(new DefinitionError(List.copyOf(path), where, "type", expected, null, null));
        }

        private DefinitionException valueError(List<Object> path, String where, String reason, @Nullable ScriptValue value) {
            return new DefinitionException(new DefinitionError(List.copyOf(path), where, "value", null, reason, value));
        }

        private static List<Object> at(List<Object> path, Object... keys) {
            var out = new ArrayList<>(path);
            Collections.addAll(out, keys);
            return out;
        }

        /**
         * The entries of {@code Object.keys(value)}: a plain object's (by name with {@link #tables}), a list's by index,
         * nothing for the rest.
         */
        private Map<String, ScriptValue> entries(@Nullable ScriptValue value) {
            if (value instanceof MapValue map && marker(value) == null) {
                if (!tables) return map.entries();
                return new java.util.TreeMap<>(map.entries());
            }
            if (value instanceof ListValue list) {
                var out = new LinkedHashMap<String, ScriptValue>();
                for (var i = 0; i < list.size(); i++) out.put(Integer.toString(i), list.get(i));
                return out;
            }
            return Map.of();
        }

        CommandSpec command(ScriptValue definition, List<Object> path, String where) throws DefinitionException {
            if (!isObject(definition)) throw typeError(path, where, "object");

            var options = new LinkedHashMap<String, ValueSpec>();
            var shorts = new HashSet<String>();
            var optionEntries = entries(orMissing(field(definition, "options")));
            for (var entry : optionEntries.entrySet()) {
                var name = entry.getKey();
                var option = entry.getValue();
                var optionPath = at(path, "options", name);
                var optionAt = where + ".options." + name;
                if (!isObject(option)) throw typeError(optionPath, optionAt, "object");

                var type = field(option, "type");
                if (type != null && !(type instanceof Text text && TYPES.contains(text.value()))) {
                    throw valueError(at(optionPath, "type"), optionAt + ".type",
                        "must be one of: 'string', 'boolean', 'number', 'integer'", null);
                }
                var choices = list(field(option, "choices"));
                if (choices != null && !(choices instanceof ListValue list && !list.isEmpty())) {
                    throw valueError(at(optionPath, "choices"), optionAt + ".choices", "must be a non-empty array", null);
                }
                var shortName = field(option, "short");
                if (shortName != null) {
                    if (!(shortName instanceof Text text) || text.value().length() != 1 || text.value().equals("-")) {
                        throw valueError(at(optionPath, "short"), optionAt + ".short", "must be a single character", null);
                    }
                    if (!shorts.add(text.value())) {
                        throw valueError(at(optionPath, "short"), optionAt + ".short", "is used twice", null);
                    }
                }
                checkCompleter(field(option, "complete"), at(optionPath, "complete"), optionAt + ".complete");
                options.put(name, value(name, option));
            }

            var positionalsValue = list(orMissing(field(definition, "positionals")));
            var positionals = new ArrayList<ValueSpec>();
            if (positionalsValue != null && !(positionalsValue instanceof ListValue)) {
                throw typeError(at(path, "positionals"), where + ".positionals", "list");
            }
            var positionalList = positionalsValue instanceof ListValue list ? list.items() : List.<ScriptValue>of();
            for (var index = 0; index < positionalList.size(); index++) {
                var positional = positionalList.get(index);
                var positionalPath = at(path, "positionals", index);
                var positionalAt = where + ".positionals[" + index + "]";
                if (!isObject(positional) || !(field(positional, "name") instanceof Text name)) {
                    throw typeError(at(positionalPath, "name"), positionalAt + ".name", "string");
                }
                if (truthy(field(positional, "variadic")) && index != positionalList.size() - 1) {
                    throw valueError(at(positionalPath, "variadic"), positionalAt + ".variadic",
                        "is only allowed on the last positional", Bool.of(true));
                }
                if (truthy(field(positional, "passthrough")) && !truthy(field(positional, "variadic"))) {
                    throw valueError(at(positionalPath, "passthrough"), positionalAt + ".passthrough",
                        "is only allowed on a variadic positional", Bool.of(true));
                }
                checkCompleter(field(positional, "complete"), at(positionalPath, "complete"), positionalAt + ".complete");
                positionals.add(value(name.value(), positional));
            }

            Map<String, CommandSpec> subcommands = null;
            var subcommandsValue = orMissing(field(definition, "subcommands"));
            if (subcommandsValue != null) {
                if (!positionals.isEmpty()) {
                    throw valueError(at(path, "positionals"), where + ".positionals", "cannot be combined with subcommands", null);
                }
                subcommands = new LinkedHashMap<>();
                for (var entry : entries(subcommandsValue).entrySet()) {
                    var subPath = at(path, "subcommands", entry.getKey());
                    var subAt = where + ".subcommands." + entry.getKey();
                    if (!"command".equals(marker(entry.getValue()))) throw typeError(subPath, subAt, "command");
                    var spec = ((MapValue) entry.getValue()).get("spec");
                    subcommands.put(entry.getKey(), command(Objects.requireNonNullElse(spec, MapValue.EMPTY), subPath, subAt));
                }
            }

            var userOptions = !optionEntries.isEmpty();
            var autoHelp = !options.containsKey(HELP);
            if (autoHelp) {
                var shortTaken = options.values().stream().anyMatch(o -> "h".equals(o.shortName()));
                options.put(HELP, new ValueSpec(HELP, TYPE_BOOLEAN, shortTaken ? null : "h", false, null, null, null,
                    null, "Show this help and exit", null, null, -1, -1, false, false, false));
            }

            var examples = new ArrayList<String>();
            if (list(orMissing(field(definition, "examples"))) instanceof ListValue items) {
                for (var example : items.items()) examples.add(display(example));
            }
            return new CommandSpec(text(field(definition, "description")), Collections.unmodifiableMap(options),
                userOptions, autoHelp, List.copyOf(positionals), subcommands == null ? null : Collections.unmodifiableMap(subcommands),
                List.copyOf(examples));
        }

        private void checkCompleter(@Nullable ScriptValue complete, List<Object> path, String where) throws DefinitionException {
            if (complete == null || "function".equals(marker(complete))) return;
            if (!(complete instanceof Text text) || !BUILTIN_KINDS.contains(text.value())) {
                throw valueError(path, where, "must be a function or one of: " + String.join(", ", BUILTIN_KINDS), null);
            }
        }

        private ValueSpec value(String name, ScriptValue def) {
            var type = field(def, "type") instanceof Text text ? text.value() : null;
            var shortName = field(def, "short") instanceof Text text ? text.value() : null;
            var choices = list(field(def, "choices")) instanceof ListValue items ? items.items() : null;
            var complete = field(def, "complete");
            return new ValueSpec(
                name, type, shortName, truthy(field(def, "multiple")), list(orMissing(field(def, "default"))), choices,
                number(field(def, "min")), number(field(def, "max")), text(field(def, "description")),
                text(field(def, "placeholder")), complete instanceof Text text ? text.value() : null, slot(complete),
                slot(field(def, "validate")), truthy(field(def, "required")), truthy(field(def, "variadic")),
                truthy(field(def, "passthrough"))
            );
        }
    }
}
