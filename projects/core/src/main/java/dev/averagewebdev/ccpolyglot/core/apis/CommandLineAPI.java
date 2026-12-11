// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.command.CommandCompleter;
import dev.averagewebdev.ccpolyglot.core.command.CommandHelp;
import dev.averagewebdev.ccpolyglot.core.command.CommandParser;
import dev.averagewebdev.ccpolyglot.core.command.CommandSpec;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The engine-internal {@code internal/command} module: util.defineCommand's logic (parsing, the help, completion and
 * the checks of a definition; {@link CommandSpec}), shared by every language's wrapper. Plain computation, none
 * blocks. The definition's functions stay with the wrapper, which sends their slots and is asked to call them.
 * <p>
 * The types are hand-written in {@code types/command.d.ts}, not generated.
 */
public class CommandLineAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/command" };
    }

    /**
     * A defined command, or what is wrong with its definition.
     *
     * @param command The command.
     * @param error   What is wrong.
     */
    public record Defined(@Nullable CommandHandle command, CommandSpec.@Nullable DefinitionError error) {
    }

    /**
     * Check a definition and make the command.
     *
     * @param definition The definition as data (functions, null and commands as markers; see {@link CommandSpec}).
     * @return The command, or what is wrong.
     */
    @ScriptFunction
    public final Defined define(ScriptValue definition) {
        try {
            return new Defined(new CommandHandle(CommandSpec.read(definition)), null);
        } catch (CommandSpec.DefinitionException e) {
            return new Defined(null, e.error());
        }
    }

    private static List<String> strings(List<?> items) {
        var out = new ArrayList<String>(items.size());
        for (var item : items) out.add(String.valueOf(item));
        return out;
    }

    /** A command made by {@link #define}. */
    public static final class CommandHandle {
        private final CommandSpec spec;

        CommandHandle(CommandSpec spec) {
            this.spec = spec;
        }

        /**
         * Parse a command line.
         *
         * @param argv     The words.
         * @param prefix   The command's name in messages.
         * @param width    The width of the help.
         * @param verdicts The verdicts of the validation functions asked for so far.
         * @return The arguments, the help, the usage error, or the next validation to make.
         * @throws ScriptException If the result is too large.
         */
        @ScriptFunction
        public final CommandParser.Result tryParse(List<?> argv, String prefix, int width, Optional<List<?>> verdicts) throws ScriptException {
            var given = new ArrayList<ScriptValue>();
            for (var verdict : verdicts.orElse(List.of())) given.add(ScriptValue.from(verdict));
            return new CommandParser(given, width).parse(spec, strings(argv), prefix);
        }

        /**
         * The usage line.
         *
         * @param prefix The command's name.
         * @return {@code Usage: …}.
         */
        @ScriptFunction
        public final String usage(String prefix) {
            return CommandHelp.usage(spec, prefix);
        }

        /**
         * The help.
         *
         * @param prefix The command's name.
         * @param width  The width.
         * @return The help text.
         */
        @ScriptFunction
        public final String help(String prefix, int width) {
            return CommandHelp.help(spec, prefix, width);
        }

        /**
         * Tab completion.
         *
         * @param words      The words before the one being completed (without the program's name).
         * @param partial    The word being completed.
         * @param candidates What the completion function asked for returned, on the second call.
         * @return The candidates, or the completion of the language to use.
         */
        @ScriptFunction
        public final CommandCompleter.Result complete(List<?> words, String partial, Optional<List<?>> candidates) {
            return new CommandCompleter(candidates.map(CommandLineAPI::strings).orElse(null)).complete(spec, strings(words), partial);
        }
    }
}
