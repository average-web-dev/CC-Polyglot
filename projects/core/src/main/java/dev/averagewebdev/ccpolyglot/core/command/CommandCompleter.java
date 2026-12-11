// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.core.command.CommandSpec.ValueSpec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Tab completion of a command line against a {@link CommandSpec}. The completions of the language (the built-in kinds
 * and the definition's functions) are left to the wrapper: the answer says which to use, and for a function the
 * wrapper completes again with its candidates, which are then filtered and sorted here.
 */
public final class CommandCompleter {
    private static final Pattern NEGATIVE = Pattern.compile("-[0-9].*", Pattern.DOTALL);

    /** What completing gave. */
    public sealed interface Result permits Done, Builtin, Call {
    }

    /** The candidates. */
    public record Done(String kind, List<String> candidates) implements Result {
    }

    /**
     * The language's built-in completion {@code builtin} ({@code file}, {@code directory}, …) of {@code partial};
     * each candidate is then put after {@code prefix} (the {@code --name=} before a value).
     */
    public record Builtin(String kind, String builtin, String partial, String prefix, List<String> words) implements Result {
    }

    /** Call the completion function in {@code slot}, then complete again with its candidates. */
    public record Call(String kind, int slot, String partial, List<String> words) implements Result {
    }

    private final @Nullable List<String> candidates;

    /** @param candidates What the function asked for by {@link Call} returned, or null on the first call. */
    public CommandCompleter(@Nullable List<String> candidates) {
        this.candidates = candidates;
    }

    /** The candidates for {@code partial}, the word being typed, after {@code words} (without the program's name). */
    public Result complete(CommandSpec spec, List<String> words, String partial) {
        var options = spec.options();
        ValueSpec pending = null;
        var afterTerminator = false;
        var positionals = 0;
        var seen = new HashSet<String>();
        var passIndex = CommandParser.passthroughIndex(spec);
        for (var i = 0; i < words.size(); i++) {
            var word = words.get(i);
            if (pending != null) {
                pending = null;
                continue;
            }
            if (passing(passIndex, positionals)) {
                positionals++;
                continue;
            }
            if (afterTerminator || !word.startsWith("-") || word.equals("-") || NEGATIVE.matcher(word).matches()) {
                var subcommands = spec.subcommands();
                if (subcommands != null && positionals == 0 && subcommands.containsKey(word)) {
                    return complete(subcommands.get(word), words.subList(i + 1, words.size()), partial);
                }
                positionals++;
                continue;
            }
            if (word.equals("--")) {
                afterTerminator = true;
                continue;
            }
            if (word.startsWith("--")) {
                var equals = word.indexOf('=', 2);
                var name = equals < 0 ? word.substring(2) : word.substring(2, equals);
                seen.add(name);
                var option = options.get(name);
                if (equals < 0 && option != null && option.takesValue()) pending = option;
                continue;
            }
            // A short option or group: the last one may take the next word.
            for (var j = 1; j < word.length(); j++) {
                var shortName = String.valueOf(word.charAt(j));
                ValueSpec option = null;
                for (var candidate : options.values()) {
                    if (shortName.equals(candidate.shortName())) {
                        option = candidate;
                        break;
                    }
                }
                if (option == null) continue;
                seen.add(option.name());
                if (option.takesValue()) {
                    if (j == word.length() - 1) pending = option;
                    break;
                }
            }
        }
        if (pending != null) return value(pending, partial, "", words, false);
        if (passing(passIndex, positionals)) afterTerminator = true;
        if (!afterTerminator && partial.startsWith("--") && partial.contains("=")) {
            var equals = partial.indexOf('=');
            var option = options.get(partial.substring(2, equals));
            if (option == null || !option.takesValue()) return done(List.of());
            return value(option, partial.substring(equals + 1), partial.substring(0, equals + 1), words, false);
        }
        if (!afterTerminator && partial.startsWith("-")) {
            var out = new ArrayList<String>();
            for (var option : options.values()) {
                if (seen.contains(option.name()) && !option.multiple()) continue;
                var name = "--" + option.name() + (option.takesValue() ? "=" : "");
                if (name.startsWith(partial)) out.add(name);
                if (partial.length() <= 2 && option.shortName() != null && ("-" + option.shortName()).startsWith(partial)) {
                    out.add("-" + option.shortName());
                }
            }
            out.sort(null);
            return done(out);
        }
        if (spec.subcommands() != null && positionals == 0) {
            return done(matching(new ArrayList<>(spec.subcommands().keySet()), partial, ""));
        }
        var defs = spec.positionals();
        ValueSpec def = null;
        if (positionals < defs.size()) {
            def = defs.get(positionals);
        } else if (!defs.isEmpty() && defs.getLast().variadic()) {
            def = defs.getLast();
        }
        if (def == null) return done(List.of());
        return value(def, partial, "", words, true);
    }

    private static boolean passing(int passIndex, int positionals) {
        return passIndex >= 0 && positionals >= passIndex && (passIndex > 0 || positionals > 0);
    }

    /** Candidates for a value: choices, the definition's function, a built-in kind; files for a plain positional. */
    private Result value(ValueSpec def, String partial, String prefix, List<String> words, boolean positional) {
        if (def.choices() != null) return done(matching(def.choiceTexts(), partial, prefix));
        if (def.completeSlot() >= 0) {
            if (candidates == null) return new Call("call", def.completeSlot(), partial, List.copyOf(words));
            return done(matching(candidates, partial, prefix));
        }
        if (def.completeKind() != null) return new Builtin("builtin", def.completeKind(), partial, prefix, List.copyOf(words));
        if (positional && (def.type() == null || def.type().equals(CommandSpec.TYPE_STRING))) {
            return new Builtin("builtin", "file", partial, prefix, List.copyOf(words));
        }
        return done(List.of());
    }

    private static List<String> matching(List<String> candidates, String partial, String prefix) {
        var out = new ArrayList<String>();
        for (var candidate : candidates) if (candidate.startsWith(partial)) out.add(prefix + candidate);
        out.sort(null);
        return out;
    }

    private static Done done(List<String> candidates) {
        return new Done("done", List.copyOf(candidates));
    }
}
