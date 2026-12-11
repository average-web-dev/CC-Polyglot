// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.core.command.CommandSpec.ValueSpec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The usage line and the help text of a {@link CommandSpec}. */
public final class CommandHelp {
    private static final int CHOICES_IN_PLACEHOLDER = 24;
    private static final int MIN_TEXT_WIDTH = 12;

    private CommandHelp() {
    }

    /** {@code Usage: name [options] <a> [b...]}. */
    public static String usage(CommandSpec spec, String prefix) {
        var parts = new ArrayList<String>();
        parts.add(prefix);
        if (spec.userOptions()) parts.add("[options]");
        for (var positional : spec.positionals()) {
            var name = CommandParser.displayName(positional);
            var dots = positional.variadic() ? "..." : "";
            parts.add(positional.required() ? "<" + name + ">" + dots : "[" + name + dots + "]");
        }
        if (spec.subcommands() != null) parts.add("<command> [args...]");
        return "Usage: " + String.join(" ", parts);
    }

    /** The help: usage, description, arguments, options, commands, examples. */
    public static String help(CommandSpec spec, String prefix, int width) {
        var out = new ArrayList<String>();
        out.add(usage(spec, prefix));
        if (spec.description() != null) {
            out.add("");
            out.addAll(wrap(spec.description(), width));
        }

        var arguments = new ArrayList<String[]>();
        for (var positional : spec.positionals()) {
            if (positional.description() == null && positional.choices() == null) continue;
            arguments.add(new String[]{ CommandParser.displayName(positional), describe(positional) });
        }
        rows(out, "Arguments", arguments, width);

        var options = new ArrayList<String[]>();
        for (var option : spec.options().values()) {
            var left = (option.shortName() != null ? "-" + option.shortName() + ", " : "    ") + "--" + option.name();
            if (option.takesValue()) left += " <" + placeholder(option, "value") + ">";
            options.add(new String[]{ left, describe(option) });
        }
        rows(out, "Options", options, width);

        Map<String, CommandSpec> subcommands = spec.subcommands() == null ? Map.of() : spec.subcommands();
        var commands = new ArrayList<String[]>();
        for (var entry : subcommands.entrySet()) {
            var description = entry.getValue().description();
            commands.add(new String[]{ entry.getKey(), description == null ? "" : description });
        }
        rows(out, "Commands", commands, width);

        if (!spec.examples().isEmpty()) {
            out.add("");
            out.add("Examples:");
            for (var example : spec.examples()) out.add("  " + example);
        }
        if (!subcommands.isEmpty()) {
            out.add("");
            out.add("Run '" + prefix + " <command> --help' for a command's options.");
        }
        return String.join("\n", out);
    }

    private static void rows(List<String> out, String title, List<String[]> entries, int width) {
        if (entries.isEmpty()) return;
        out.add("");
        out.add(title + ":");
        var longest = 0;
        for (var entry : entries) longest = Math.max(longest, entry[0].length());
        var column = Math.min(longest + 4, Math.floorDiv(width, 2));
        var indent = " ".repeat(Math.max(column, 0));
        for (var entry : entries) {
            var left = entry[0];
            var lines = wrap(entry[1], Math.max(width - column, MIN_TEXT_WIDTH));
            if (left.length() + 2 + 2 > column) {
                out.add("  " + left);
                for (var line : lines) out.add(indent + line);
            } else {
                out.add(stripEnd(padEnd("  " + left, column) + lines.getFirst()));
                for (var line : lines.subList(1, lines.size())) out.add(indent + line);
            }
        }
    }

    private static String padEnd(String text, int width) {
        return text.length() >= width ? text : text + " ".repeat(width - text.length());
    }

    private static String stripEnd(String text) {
        var end = text.length();
        while (end > 0 && text.charAt(end - 1) == ' ') end--;
        return text.substring(0, end);
    }

    /** The name of the value in the help: the placeholder, short choices, {@code n} for numbers, or the fallback. */
    static String placeholder(ValueSpec def, String fallback) {
        if (def.placeholder() != null) return def.placeholder();
        var choices = choicesPlaceholder(def);
        if (choices != null) return choices;
        return def.numeric() ? "n" : fallback;
    }

    private static @Nullable String choicesPlaceholder(ValueSpec def) {
        if (def.choices() == null) return null;
        var joined = CommandSpec.join(def.choices(), "|");
        return joined.length() <= CHOICES_IN_PLACEHOLDER ? joined : null;
    }

    /** The description with the choices (unless the placeholder shows them) and the default. */
    static String describe(ValueSpec def) {
        var text = def.description() == null ? "" : def.description();
        if (def.choices() != null && choicesPlaceholder(def) == null) {
            text += (text.isEmpty() ? "" : " ") + "(one of: " + CommandSpec.join(def.choices(), ", ") + ")";
        }
        var fallback = def.defaultValue();
        if (fallback != null && !(fallback instanceof Bool bool && !bool.value())
            && !(fallback instanceof ListValue list && list.isEmpty())) {
            var shown = fallback instanceof ListValue list ? CommandSpec.join(list.items(), ", ") : CommandSpec.display(fallback);
            text += (text.isEmpty() ? "" : " ") + "(default: " + shown + ")";
        }
        return text;
    }

    /** Break {@code text} into lines of at most {@code width} characters (at spaces; explicit newlines are kept). */
    public static List<String> wrap(String text, int width) {
        var lines = new ArrayList<String>();
        for (var paragraph : text.split("\n", -1)) {
            var line = "";
            for (var word : paragraph.split(" +", -1)) {
                if (line.isEmpty()) {
                    line = word;
                } else if (line.length() + 1 + word.length() <= width) {
                    line += " " + word;
                } else {
                    lines.add(line);
                    line = word;
                }
            }
            lines.add(line);
        }
        return lines;
    }
}
