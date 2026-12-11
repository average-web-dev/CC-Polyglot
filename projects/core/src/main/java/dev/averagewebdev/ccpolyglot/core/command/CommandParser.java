// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.command.CommandSpec.ValueSpec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Parses a command line against a {@link CommandSpec}, GNU style: options and positionals in any order, {@code --}
 * ends the options, {@code -rf}, {@code -n5}, {@code --name=value}. A command with subcommands takes the first
 * positional as the subcommand's name and hands everything after it to the subcommand. A {@code passthrough}
 * positional takes the words after the positionals before it as they are. A word that looks like a negative number
 * ({@code -1}) is a positional unless the command has a digit as a short option.
 * <p>
 * Validation functions belong to the language: the parser stops at the first value whose function has no verdict yet
 * and asks for it ({@link Validate}); the wrapper calls the function and parses again with the verdicts so far. So the
 * functions are called in the order and number they would be if the parser called them itself.
 */
public final class CommandParser {
    private static final Pattern NEGATIVE_NUMBER = Pattern.compile("-[0-9]+(\\.[0-9]+)?");
    private static final Pattern DIGIT = Pattern.compile("[0-9]");

    /** What parsing gave. */
    public sealed interface Result permits Ok, Help, Failure, Validate {
    }

    /** The arguments. */
    public record Ok(String kind, Args args) implements Result {
    }

    /** {@code --help} was given: the help of {@code command}. */
    public record Help(String kind, String help, String command) implements Result {
    }

    /** A wrong command line: the message (without the program's name), the command it is about and its usage. */
    public record Failure(String kind, String message, String command, String usage) implements Result {
    }

    /** A validation function must be called with {@code value}; parse again with its verdict added. */
    public record Validate(String kind, int slot, ScriptValue value) implements Result {
    }

    /**
     * A parsed command line.
     *
     * @param values      Every option's value ({@link Absent} for undefined); an object, as is {@code positionals}.
     * @param names       The options' names (for a language where an undefined value leaves no key).
     * @param given       The options given.
     * @param positionals The positionals by name ({@link Absent} for undefined).
     * @param rest        The positionals as given.
     * @param subcommand  The subcommand given, or null.
     */
    public record Args(
        MapValue values, List<String> names, List<String> given, MapValue positionals, List<String> rest,
        @Nullable Subcommand subcommand
    ) {
    }

    public record Subcommand(String name, Args args) {
    }

    private final List<ScriptValue> verdicts;
    private final int width;
    private int asked;

    /**
     * @param verdicts The verdicts of the validation functions so far, in order: true, a message, or anything else for
     *                 a value that is not valid.
     * @param width    The width of the help.
     */
    public CommandParser(List<ScriptValue> verdicts, int width) {
        this.verdicts = verdicts;
        this.width = width;
    }

    // ── Tokens (util.parseArgs's tokenize) ──────────────────────────────────────

    enum TokenKind { OPTION, POSITIONAL, TERMINATOR }

    record Token(TokenKind kind, String name, String rawName, int index, @Nullable String value, boolean inlineValue) {
        static Token positional(int index, String value) {
            return new Token(TokenKind.POSITIONAL, "", "", index, value, false);
        }

        /** A positional's word. */
        String word() {
            return Objects.requireNonNull(value);
        }
    }

    private static String longForShort(char shortName, Map<String, ValueSpec> options) {
        var key = String.valueOf(shortName);
        for (var option : options.values()) if (key.equals(option.shortName())) return option.name();
        return key;
    }

    /** {@code string} for an option with a value, {@code boolean} for a flag, null for no option. */
    private static @Nullable String typeOf(String name, Map<String, ValueSpec> options) {
        var option = options.get(name);
        return option == null ? null : option.takesValue() ? CommandSpec.TYPE_STRING : CommandSpec.TYPE_BOOLEAN;
    }

    private static boolean takesString(char shortName, Map<String, ValueSpec> options) {
        return CommandSpec.TYPE_STRING.equals(typeOf(longForShort(shortName, options), options));
    }

    static List<Token> tokenize(List<String> args, Map<String, ValueSpec> options) {
        var tokens = new ArrayList<Token>();
        var index = -1;
        var remaining = new ArrayList<>(args);
        var groupCount = 0;
        while (!remaining.isEmpty()) {
            var arg = remaining.removeFirst();
            var next = remaining.isEmpty() ? null : remaining.getFirst();
            if (groupCount > 0) groupCount--;
            else index++;

            if (arg.equals("--")) {
                tokens.add(new Token(TokenKind.TERMINATOR, "", "", index, null, false));
                for (var rest : remaining) tokens.add(Token.positional(++index, rest));
                break;
            }
            var startsShort = arg.length() >= 2 && arg.charAt(0) == '-' && arg.charAt(1) != '-';
            if (startsShort && arg.length() == 2) {
                var name = longForShort(arg.charAt(1), options);
                String value = null;
                if (CommandSpec.TYPE_STRING.equals(typeOf(name, options)) && next != null) value = remaining.removeFirst();
                tokens.add(new Token(TokenKind.OPTION, name, arg, index, value, false));
                if (value != null) index++;
                continue;
            }
            if (startsShort && !takesString(arg.charAt(1), options)) {
                // A group of short flags (`-rf`); the first option with a value takes the rest of the word.
                var expanded = new ArrayList<String>();
                for (var i = 1; i < arg.length(); i++) {
                    var shortName = arg.charAt(i);
                    if (!takesString(shortName, options) || i == arg.length() - 1) {
                        expanded.add("-" + shortName);
                    } else {
                        expanded.add("-" + arg.substring(i));
                        break;
                    }
                }
                remaining.addAll(0, expanded);
                groupCount = expanded.size();
                continue;
            }
            if (startsShort) {
                var name = longForShort(arg.charAt(1), options);
                tokens.add(new Token(TokenKind.OPTION, name, "-" + arg.charAt(1), index, arg.substring(2), true));
                continue;
            }
            if (arg.length() > 2 && arg.startsWith("--") && arg.indexOf('=', 3) < 0) {
                var name = arg.substring(2);
                String value = null;
                if (CommandSpec.TYPE_STRING.equals(typeOf(name, options)) && next != null) value = remaining.removeFirst();
                tokens.add(new Token(TokenKind.OPTION, name, arg, index, value, false));
                if (value != null) index++;
                continue;
            }
            if (arg.length() > 2 && arg.startsWith("--")) {
                var eq = arg.indexOf('=');
                tokens.add(new Token(TokenKind.OPTION, arg.substring(2, eq), arg.substring(0, eq), index,
                    arg.substring(eq + 1), true));
                continue;
            }
            tokens.add(Token.positional(index, arg));
        }
        return tokens;
    }

    // ── Parsing ─────────────────────────────────────────────────────────────────

    /** A converted value, or what ends the parse. */
    private record Converted(@Nullable ScriptValue value, @Nullable Result end) {
    }

    private Failure fail(CommandSpec spec, String prefix, String message) {
        return new Failure("error", message, prefix, CommandHelp.usage(spec, prefix));
    }

    /** The positional's name in messages. */
    static String displayName(ValueSpec def) {
        return def.placeholder() != null ? def.placeholder() : def.name();
    }

    /** Convert and check one value of an option or positional. */
    private Converted convert(CommandSpec spec, String prefix, ValueSpec def, String raw, String what) {
        ScriptValue value = Text.of(raw);
        if (def.numeric()) {
            var n = JsNumber.trim(raw).isEmpty() ? Double.NaN : JsNumber.parse(raw);
            if (Double.isNaN(n)) return failed(spec, prefix, what + ": '" + raw + "' is not a number");
            if (CommandSpec.TYPE_INTEGER.equals(def.type()) && !JsNumber.isInteger(n)) {
                return failed(spec, prefix, what + ": '" + raw + "' is not an integer");
            }
            if (def.min() != null && n < def.min()) {
                return failed(spec, prefix, what + ": must be at least " + JsNumber.toString(def.min()) + ", got " + raw);
            }
            if (def.max() != null && n > def.max()) {
                return failed(spec, prefix, what + ": must be at most " + JsNumber.toString(def.max()) + ", got " + raw);
            }
            value = ScriptValue.number(n);
        }
        if (def.choices() != null && !def.choices().contains(Text.of(raw))) {
            return failed(spec, prefix, what + ": '" + raw + "' is not one of " + String.join(", ", def.choiceTexts()));
        }
        if (def.validateSlot() >= 0) {
            if (asked >= verdicts.size()) return new Converted(null, new Validate("validate", def.validateSlot(), value));
            var verdict = verdicts.get(asked++);
            if (!(verdict instanceof Bool bool && bool.value())) {
                var message = verdict instanceof Text text && !text.value().isEmpty() ? text.value() : "'" + raw + "' is not valid";
                return failed(spec, prefix, what + ": " + message);
            }
        }
        return new Converted(value, null);
    }

    private Converted failed(CommandSpec spec, String prefix, String message) {
        return new Converted(null, fail(spec, prefix, message));
    }

    /** The index of the passthrough positional, or -1. */
    static int passthroughIndex(CommandSpec spec) {
        var last = spec.positionals().size() - 1;
        return last >= 0 && spec.positionals().get(last).passthrough() ? last : -1;
    }

    /** Parse {@code argv}; {@code prefix} is the command's name in messages. */
    public Result parse(CommandSpec spec, List<String> argv, String prefix) {
        var options = spec.options();
        var tokens = tokenize(argv, options);
        var values = new LinkedHashMap<String, ScriptValue>();
        var given = new LinkedHashSet<String>();
        var positionalValues = new ArrayList<String>();
        var subcommands = spec.subcommands();
        var passIndex = passthroughIndex(spec);
        var digitShort = options.values().stream()
            .anyMatch(o -> o.shortName() != null && DIGIT.matcher(o.shortName()).matches());
        var numberIndex = -1;

        for (var token : tokens) {
            if (token.kind() == TokenKind.TERMINATOR) continue;
            if (token.kind() == TokenKind.OPTION && token.index() == numberIndex) continue;
            if (token.kind() == TokenKind.OPTION && !digitShort && !token.rawName().startsWith("--")
                && NEGATIVE_NUMBER.matcher(argv.get(token.index())).matches()) {
                // `-1`: a negative number. Its digits are one token each; the first stands for the word.
                numberIndex = token.index();
                token = Token.positional(token.index(), argv.get(token.index()));
            }
            if (token.kind() == TokenKind.POSITIONAL) {
                if (passIndex >= 0 && positionalValues.size() == passIndex) {
                    positionalValues.addAll(argv.subList(token.index(), argv.size()));
                    break;
                }
                if (subcommands != null && positionalValues.isEmpty()) {
                    var name = token.word();
                    var sub = subcommands.get(name);
                    if (sub == null) return fail(spec, prefix, "unknown command '" + name + "'");
                    // Options before the subcommand's name are checked first (and --help is this level's).
                    defaults(values, given, options);
                    if (helpAsked(spec, values)) return new Help("help", CommandHelp.help(spec, prefix, width), prefix);
                    var outcome = parse(sub, argv.subList(token.index() + 1, argv.size()), prefix + " " + name);
                    if (!(outcome instanceof Ok ok)) return outcome;
                    return new Ok("ok", new Args(MapValue.of(values), List.copyOf(options.keySet()), List.copyOf(given), MapValue.EMPTY, List.of(),
                        new Subcommand(name, ok.args())));
                }
                positionalValues.add(token.word());
                if (passIndex >= 0 && positionalValues.size() == passIndex) {
                    positionalValues.addAll(argv.subList(token.index() + 1, argv.size()));
                    break;
                }
                continue;
            }
            var option = options.get(token.name());
            if (option == null) return fail(spec, prefix, "unknown option '" + token.rawName() + "'");
            // As JavaScript's template string shows a missing short name: `-undefined`.
            var display = token.rawName().startsWith("--") ? token.rawName()
                : "-" + (option.shortName() == null ? "undefined" : option.shortName());
            if (!option.takesValue()) {
                if (token.value() != null && token.inlineValue()) {
                    return fail(spec, prefix, "option '" + display + "' does not take a value");
                }
                values.put(token.name(), Bool.of(true));
                given.add(token.name());
                continue;
            }
            var raw = token.value();
            if (raw == null) return fail(spec, prefix, "option '" + display + "' needs a value");
            if (!token.inlineValue() && raw.length() > 1 && raw.startsWith("-")
                && !(option.numeric() && !Double.isNaN(JsNumber.parse(raw)))) {
                var inline = token.rawName().startsWith("--") ? display + "=" + raw : "--" + token.name() + "=" + raw;
                return fail(spec, prefix, "option '" + display + "' needs a value (to pass one starting with '-', use "
                    + inline + ")");
            }
            var converted = convert(spec, prefix, option, raw, "option '" + display + "'");
            if (converted.end() != null) return converted.end();
            if (option.multiple()) {
                var list = values.get(token.name()) instanceof ListValue items ? new ArrayList<>(items.items()) : new ArrayList<ScriptValue>();
                list.add(converted.value());
                values.put(token.name(), ListValue.of(list));
            } else {
                values.put(token.name(), converted.value());
            }
            given.add(token.name());
        }

        defaults(values, given, options);
        if (helpAsked(spec, values)) return new Help("help", CommandHelp.help(spec, prefix, width), prefix);

        // Positionals, in order; a variadic last one takes the rest.
        var positionals = new LinkedHashMap<String, ScriptValue>();
        var index = 0;
        for (var def : spec.positionals()) {
            if (def.variadic()) {
                var list = new ArrayList<ScriptValue>();
                for (; index < positionalValues.size(); index++) {
                    var converted = convert(spec, prefix, def, positionalValues.get(index), displayName(def));
                    if (converted.end() != null) return converted.end();
                    list.add(converted.value());
                }
                if (def.required() && list.isEmpty()) return fail(spec, prefix, "missing argument <" + displayName(def) + ">");
                positionals.put(def.name(), ListValue.of(list));
                continue;
            }
            if (index >= positionalValues.size()) {
                if (def.required()) return fail(spec, prefix, "missing argument <" + displayName(def) + ">");
                positionals.put(def.name(), Absent.INSTANCE);
                continue;
            }
            var converted = convert(spec, prefix, def, positionalValues.get(index), displayName(def));
            if (converted.end() != null) return converted.end();
            positionals.put(def.name(), converted.value());
            index++;
        }
        if (index < positionalValues.size()) {
            return fail(spec, prefix, "unexpected argument '" + positionalValues.get(index) + "'");
        }
        return new Ok("ok", new Args(MapValue.of(values), List.copyOf(options.keySet()), List.copyOf(given), MapValue.of(positionals),
            List.copyOf(positionalValues), null));
    }

    private static boolean helpAsked(CommandSpec spec, Map<String, ScriptValue> values) {
        return spec.autoHelp() && values.get("help") instanceof Bool bool && bool.value();
    }

    /** Defaults for the options not given (false for flags, [] for {@code multiple}, else undefined). */
    private static void defaults(Map<String, ScriptValue> values, Set<String> given, Map<String, ValueSpec> options) {
        for (var option : options.values()) {
            if (given.contains(option.name())) continue;
            if (option.defaultValue() != null) {
                values.put(option.name(), option.defaultValue());
            } else if (option.multiple()) {
                values.put(option.name(), ListValue.EMPTY);
            } else {
                values.put(option.name(), option.takesValue() ? Absent.INSTANCE : Bool.of(false));
            }
        }
    }
}
