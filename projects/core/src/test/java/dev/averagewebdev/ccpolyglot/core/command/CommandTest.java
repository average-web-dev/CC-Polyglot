// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parser, help, completion and definition checks of util.defineCommand. The ROM's src/test/ts/stdio/command.ts
 * checks the same through the JavaScript wrapper.
 */
class CommandTest {
    /** An ordered map from alternating keys and values. */
    private static Map<String, Object> map(Object... entries) {
        var out = new LinkedHashMap<String, Object>();
        for (var i = 0; i < entries.length; i += 2) out.put((String) entries[i], entries[i + 1]);
        return out;
    }

    private static Map<String, Object> function(int slot) {
        return map("$kind", "function", "slot", slot);
    }

    private static CommandSpec spec(Map<String, Object> definition) throws Exception {
        return CommandSpec.read(data(definition));
    }

    /** A definition as a script's object arrives: maps as objects ({@link MapValue}), lists as lists. */
    private static ScriptValue data(Object value) throws Exception {
        if (value instanceof Map<?, ?> map) {
            var out = new LinkedHashMap<String, ScriptValue>();
            for (var entry : map.entrySet()) out.put((String) entry.getKey(), data(entry.getValue()));
            return MapValue.of(out);
        }
        if (value instanceof List<?> list) {
            var out = new ArrayList<ScriptValue>();
            for (var item : list) out.add(data(item));
            return ListValue.of(out);
        }
        return ScriptValue.from(value);
    }

    /** ls from command.ts; validate of --depth is slot 0. */
    private static CommandSpec ls() throws Exception {
        return spec(map(
            "description", "List files.",
            "options", map(
                "all", map("type", "boolean", "short", "a", "description", "Show hidden files"),
                "recursive", map("type", "boolean", "short", "r"),
                "depth", map("type", "integer", "description", "How deep", "validate", function(0)),
                "sort", map("choices", List.of("name", "size"), "default", "name", "description", "Order"),
                "ignore", map("type", "string", "multiple", true, "short", "I")
            ),
            "positionals", List.of(map("name", "path", "description", "Where", "complete", "directory")),
            "examples", List.of("ls -a /rom")
        ));
    }

    private static CommandParser.Result parse(CommandSpec spec, List<ScriptValue> verdicts, String... argv) {
        return new CommandParser(verdicts, 79).parse(spec, List.of(argv), "ls");
    }

    private static String error(CommandSpec spec, String... argv) {
        return assertInstanceOf(CommandParser.Failure.class, parse(spec, List.of(Bool.of(true)), argv)).message();
    }

    @Test
    void parses() throws Exception {
        var ok = assertInstanceOf(CommandParser.Ok.class,
            parse(ls(), List.of(Bool.of(true)), "-ar", "--depth", "3", "/rom", "-I", "x", "--ignore=y"));
        var values = ok.args().values();
        assertEquals(Bool.of(true), values.get("all"));
        assertEquals(Int.of(3), values.get("depth"));
        assertEquals(Text.of("name"), values.get("sort"));
        assertEquals(ListValue.of(Text.of("x"), Text.of("y")), values.get("ignore"));
        assertEquals(Bool.of(false), values.get("help"));
        assertEquals(Text.of("/rom"), ok.args().positionals().get("path"));
        assertEquals(List.of("all", "recursive", "depth", "ignore"), ok.args().given());
    }

    @Test
    void asksForValidations() throws Exception {
        var ask = assertInstanceOf(CommandParser.Validate.class, parse(ls(), List.of(), "--depth=-1"));
        assertEquals(0, ask.slot());
        assertEquals(Int.of(-1), ask.value());
        var failure = assertInstanceOf(CommandParser.Failure.class, parse(ls(), List.of(Text.of("must not be negative")), "--depth=-1"));
        assertEquals("option '--depth': must not be negative", failure.message());
        var rejected = assertInstanceOf(CommandParser.Failure.class, parse(spec(map("options", map("depth",
            map("type", "integer", "validate", function(0))))), List.of(Bool.of(false)), "--depth", "2"));
        assertEquals("option '--depth': '2' is not valid", rejected.message());
    }

    @Test
    void usageErrors() throws Exception {
        var ls = ls();
        assertEquals("unknown option '--nope'", error(ls, "--nope"));
        assertEquals("unknown option '-z'", error(ls, "-z"));
        assertEquals("option '--depth' needs a value", error(ls, "--depth"));
        assertEquals("option '--depth': 'x' is not a number", error(ls, "--depth", "x"));
        assertEquals("option '--depth': '1.5' is not an integer", error(ls, "--depth=1.5"));
        assertEquals("option '--sort': 'date' is not one of name, size", error(ls, "--sort", "date"));
        assertEquals("option '--all' does not take a value", error(ls, "--all=1"));
        assertEquals("unexpected argument 'b'", error(ls, "a", "b"));
        assertEquals("option '--sort' needs a value (to pass one starting with '-', use --sort=-x)", error(ls, "--sort", "-x"));
    }

    @Test
    void negativeNumbersArePositionals() throws Exception {
        var spec = spec(map("positionals", List.of(map("name", "n", "type", "number", "min", -5))));
        var ok = assertInstanceOf(CommandParser.Ok.class, parse(spec, List.of(), "-1.5"));
        assertEquals(-1.5, ((dev.averagewebdev.ccpolyglot.api.scripting.value.Float) ok.args().positionals().get("n")).value());
        assertEquals("n: must be at least -5, got -7", error(spec, "-7"));
    }

    @Test
    void help() throws Exception {
        var text = CommandHelp.help(ls(), "ls", 79);
        assertTrue(text.startsWith("Usage: ls [options] [path]\n\nList files.\n"), text);
        assertTrue(text.contains("\n  -r, --recursive\n"), text);
        assertTrue(text.contains("\n      --sort <name|size>  Order (default: name)\n"), text);
        assertTrue(text.matches("(?s).*\n  -h, --help +Show this help and exit\n.*"), text);
        assertTrue(text.endsWith("\nExamples:\n  ls -a /rom"), text);
        var help = assertInstanceOf(CommandParser.Help.class, parse(ls(), List.of(), "-a", "--help"));
        assertEquals(text, help.help());
    }

    @Test
    void subcommands() throws Exception {
        var start = map("description", "Start it", "positionals", List.of(map("name", "unit", "required", true,
            "complete", function(0))), "options", map("now", map("type", "boolean")));
        var tool = spec(map("options", map("verbose", map("type", "boolean", "short", "v")),
            "subcommands", map("start", map("$kind", "command", "spec", start))));
        var ok = assertInstanceOf(CommandParser.Ok.class, new CommandParser(List.of(), 79).parse(tool,
            List.of("-v", "start", "--now", "beta"), "tool"));
        assertEquals("start", ok.args().subcommand().name());
        assertEquals(Text.of("beta"), ok.args().subcommand().args().positionals().get("unit"));
        var failure = assertInstanceOf(CommandParser.Failure.class, new CommandParser(List.of(), 79).parse(tool,
            List.of("start"), "tool"));
        assertEquals("tool start", failure.command());
        assertEquals("missing argument <unit>", failure.message());
        assertEquals("Usage: tool start [options] <unit>", failure.usage());

        var call = assertInstanceOf(CommandCompleter.Call.class, new CommandCompleter(null).complete(tool, List.of("-v", "start"), "g"));
        assertEquals(0, call.slot());
        assertEquals(List.of(), call.words());
        var done = assertInstanceOf(CommandCompleter.Done.class, new CommandCompleter(List.of("gamma", "alpha", "gx"))
            .complete(tool, List.of("-v", "start"), "g"));
        assertEquals(List.of("gamma", "gx"), done.candidates());
    }

    @Test
    void completes() throws Exception {
        var ls = ls();
        var completer = new CommandCompleter(null);
        assertEquals(List.of("--depth="), ((CommandCompleter.Done) completer.complete(ls, List.of(), "--d")).candidates());
        assertEquals(List.of("--depth=", "--help", "--ignore=", "--recursive", "--sort=", "-I", "-h", "-r"),
            ((CommandCompleter.Done) completer.complete(ls, List.of("-a"), "-")).candidates());
        assertEquals(List.of("--sort=size"), ((CommandCompleter.Done) completer.complete(ls, List.of(), "--sort=s")).candidates());
        var builtin = assertInstanceOf(CommandCompleter.Builtin.class, completer.complete(ls, List.of(), "/r"));
        assertEquals("directory", builtin.builtin());
        assertEquals("/r", builtin.partial());
    }

    @Test
    void checksDefinitions() {
        var type = assertThrows(CommandSpec.DefinitionException.class, () -> spec(map("options", map("x", map("type", "float")))));
        assertEquals("definition.options.x.type", type.error().where());
        assertEquals(List.of("options", "x", "type"), type.error().path());
        var variadic = assertThrows(CommandSpec.DefinitionException.class,
            () -> spec(map("positionals", List.of(map("name", "a", "variadic", true), map("name", "b")))));
        assertEquals("definition.positionals[0].variadic", variadic.error().where());
        assertEquals(Bool.of(true), variadic.error().value());
        var subcommand = assertThrows(CommandSpec.DefinitionException.class,
            () -> spec(map("subcommands", map("x", map("description", "not a command")))));
        assertEquals("command", subcommand.error().expected());
        var shortTwice = assertThrows(CommandSpec.DefinitionException.class,
            () -> spec(map("options", map("a", map("short", "x"), "b", map("short", "x")))));
        assertEquals("is used twice", shortTwice.error().reason());
    }

    @Test
    void wraps() {
        assertEquals(List.of("one two", "three", "", "four"), CommandHelp.wrap("one two three\n\nfour", 8));
    }
}
