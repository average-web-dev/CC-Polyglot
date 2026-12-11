// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import jdk.javadoc.doclet.Doclet;
import jdk.javadoc.doclet.DocletEnvironment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.lang.model.util.ElementFilter;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The neutral model of the fixture, and the TS forms of declared signatures (#82): overloads, unions, {@code @Skippable} parameters, varargs, callbacks and
 * options records. The fixture declares its own annotations: the doclet matches them by simple name.
 */
class ApiDocletTest {
    private static final String FIXTURE = """
        package fixture;

        import java.util.Optional;

        @interface ScriptFunction { String[] value() default {}; }
        @interface Wraps {}
        @interface ScriptOptions {}
        @interface Skippable {}
        @interface OneOf { String[] value(); }
        @interface Nullable {}
        interface ScriptCallback<T> {}

        /**
         * A sample module.
         *
         * @cc.module internal/sample
         */
        public class SampleAPI {
            public sealed interface Choice permits Name, Options {}

            @Wraps
            public record Name(@OneOf({ "a", "b" }) String name) implements Choice {}

            @ScriptOptions
            public record Options(@Nullable Boolean flag) implements Choice {}

            /** Pick a text (a – z, …). */
            @ScriptFunction
            public final String pick(String text) { return text; }

            /** Pick a number. */
            @ScriptFunction
            public final String pick(double number) { return ""; }

            /** Write data. */
            @ScriptFunction
            public final void write(String path, @Skippable Optional<Double> mode, String data) {}

            /** Add numbers. */
            @ScriptFunction
            public final double sum(String label, double... values) { return 0; }

            /** Call back later. */
            @ScriptFunction
            public final void later(ScriptCallback<String> done) {}

            /** Choose something. */
            @ScriptFunction
            public final void choose(Optional<Choice> choice) {}

            public sealed interface Payload permits Text, Data {}

            @Wraps
            public record Text(String text) implements Payload {}

            @Wraps
            public record Data(java.nio.ByteBuffer bytes) implements Payload {}

            /** Send text or bytes. */
            @ScriptFunction
            public final void send(Payload payload) {}

            /**
             * Tag it.
             *
             * @cc-r.param mode {@code 'x' | null}
             */
            @ScriptFunction
            public final void tag(Optional<String> mode) {}

            /** Copy, then call back. */
            @ScriptFunction
            public final void copy(Optional<Double> mode, ScriptCallback<Boolean> done) {}
        }
        """;

    /** Run a doclet over one source file of package {@code fixture}; whether it succeeded. */
    private static boolean runDoclet(Path dir, String className, String source, Class<? extends Doclet> doclet, Path out)
        throws IOException {
        return runDoclet(dir, className, source, doclet, out, List.of());
    }

    private static boolean runDoclet(
        Path dir, String className, String source, Class<? extends Doclet> doclet, Path out, List<String> extra
    ) throws IOException {
        var file = dir.resolve("src/fixture/" + className + ".java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        var tool = ToolProvider.getSystemDocumentationTool();
        var files = tool.getStandardFileManager(null, null, null);
        var options = new java.util.ArrayList<>(out == null ? List.of("-quiet") : List.of("-d", out.toString(), "-quiet"));
        options.addAll(extra);
        return tool.getTask(null, files, null, doclet, options, files.getJavaFileObjects(file)).call();
    }

    /** A doclet that only builds the model, for the tests to look at. */
    public static final class ModelDoclet extends ApiDoclet {
        static ApiModel model;

        @Override
        public boolean run(DocletEnvironment env) {
            model = new ModelBuilder(env.getDocTrees(), env.getElementUtils())
                .build(ElementFilter.typesIn(env.getIncludedElements()));
            return true;
        }
    }

    @Test
    void the_model_is_neutral(@TempDir Path dir) throws IOException {
        assertTrue(runDoclet(dir, "SampleAPI", FIXTURE, ModelDoclet.class, null), "the doclet runs");
        var model = ModelDoclet.model;

        var module = model.modules().getFirst();
        assertEquals("internal/sample", module.id());
        assertEquals(ModuleDef.Kind.MODULE, module.kind());
        assertEquals("A sample module.", module.doc().summary());

        var pick = module.functions().stream().filter(f -> f.names().equals(List.of("pick"))).findFirst().orElseThrow();
        assertEquals("Pick a text (a – z, …).", pick.doc().summary(), "non-ASCII text is kept as it is");

        var send = module.functions().stream().filter(f -> f.names().equals(List.of("send"))).findFirst().orElseThrow();
        assertEquals(
            new Type.Union("Payload", List.of(Type.TEXT, Type.BYTES)), send.params().getFirst().type(),
            "a union of @Wraps records is the union of their values"
        );

        var choose = module.functions().stream().filter(f -> f.names().equals(List.of("choose"))).findFirst().orElseThrow();
        var choice = choose.params().getFirst();
        assertTrue(choice.optional());
        assertEquals(new Type.Union("Choice", List.of(
            new Type.Literals(List.of("a", "b")), new Type.Named("Options", "fixture.SampleAPI.Options")
        )), choice.type());

        var later = module.functions().stream().filter(f -> f.names().equals(List.of("later"))).findFirst().orElseThrow();
        assertEquals(new Type.Callback(Type.TEXT), later.params().getFirst().type());

        var tag = module.functions().stream().filter(f -> f.names().equals(List.of("tag"))).findFirst().orElseThrow();
        assertEquals(Type.TEXT, tag.params().getFirst().type(), "the model is the declaration");
        assertEquals(List.of("'x' | null"), tag.doc().overrides("cc-r.param").stream().map(v -> v.substring(5)).toList(),
            "the TS override is kept for the backend");

        var options = model.records().get("fixture.SampleAPI.Options");
        assertTrue(options.options());
        assertTrue(options.components().getFirst().nullable());
    }

    private static final String IMPRECISE = """
        package fixture;

        @interface ScriptFunction {}

        /** @cc.module internal/imprecise */
        public class ImpreciseAPI {
            /** Anything. */
            @ScriptFunction
            public final Object get() { return null; }
        }
        """;

    @Test
    void an_unknown_type_fails(@TempDir Path dir) throws IOException {
        assertFalse(runDoclet(dir, "ImpreciseAPI", IMPRECISE, ApiDoclet.class, dir.resolve("out")),
            "an Object return without @cc-r.return fails the run");
    }

    private static final String OPEN = """
        package fixture;

        import java.util.Map;
        import java.util.Set;

        @interface ScriptFunction {}
        @interface OpenFields {}
        class ScriptObject<K, V> {}
        class Detail<R> {}

        /** @cc.module internal/open */
        public class OpenAPI {
            /**
             * An item.
             *
             * @param name Its id.
             * @param count How many.
             * @cc.open Other mods add fields.
             */
            @OpenFields
            public record Item(String name, Integer count) {}

            /**
             * Counts by name.
             *
             * @return The counts.
             * @cc.open REASON
             */
            @ScriptFunction
            public final ScriptObject<String, Integer> counts() { return null; }

            /** By slot. */
            @ScriptFunction
            public final Map<Integer, Detail<Item>> slots() { return null; }

            /** The tags. */
            @ScriptFunction
            public final Set<String> tags() { return null; }

            /**
             * By name.
             *
             * @cc.map REASON
             */
            @ScriptFunction
            public final Map<String, Integer> byName() { return null; }
        }
        """;

    @Test
    void maps_sets_and_open_objects(@TempDir Path dir) throws IOException {
        var out = dir.resolve("out");
        assertTrue(runDoclet(dir, "OpenAPI", OPEN, ApiDoclet.class, out), "the doclet runs");
        var module = Files.readString(out.resolve("OpenAPI.d.ts"));
        assertTrue(module.contains("counts(): Record<string, number>;"), module);
        assertTrue(module.contains("slots(): Map<number, Item>;"), module);
        assertTrue(module.contains("tags(): Set<string>;"), module);
        assertTrue(module.contains("byName(): Map<string, number>;"), module);
        var item = Files.readString(out.resolve("Item.d.ts"));
        assertTrue(item.contains("[field: string]: unknown;"), item);

        // Without the reasons the run fails.
        var noReasons = dir.resolve("plain");
        Files.createDirectories(noReasons);
        assertFalse(runDoclet(noReasons, "OpenAPI", OPEN.replace("@cc.open REASON", "").replace("@cc.map REASON", ""),
            ApiDoclet.class, noReasons.resolve("out")), "an open object or a text-keyed map needs a reason");
    }

    @Test
    void declared_signatures_become_overloads(@TempDir Path dir) throws IOException {
        var out = dir.resolve("out");
        assertTrue(runDoclet(dir, "SampleAPI", FIXTURE, ApiDoclet.class, out), "the doclet runs");

        var module = Files.readString(out.resolve("SampleAPI.d.ts"));
        for (var line : List.of(
            "pick(text: string): string;",
            "pick(number: number): string;",
            "write(path: string, mode: number | undefined, data: string): void;",
            "write(path: string, data: string): void;",
            "sum(label: string, ...values: number[]): number;",
            "later(done: (value: string) => void): void;",
            "choose(choice?: \"a\" | \"b\" | Options): void;",
            "copy(mode: number | undefined, done: (value: boolean) => void): void;",
            "send(payload: string | ArrayBufferView | ArrayBuffer): void;",
            "tag(mode?: 'x' | null): void;"
        )) {
            assertTrue(module.contains("    " + line + "\n"), () -> "missing " + line + " in\n" + module);
        }
        assertEquals("interface Options {\n    flag?: boolean;\n}\n", Files.readString(out.resolve("Options.d.ts")));

        var promises = Files.readString(out.resolve("SampleAPIPromises.d.ts"));
        assertTrue(promises.contains("    sum(label: string, ...values: number[]): Promise<number>;\n"), promises);

        var man = Files.readString(out.resolve("man/lib/internal/sample.md"));
        assertTrue(man.startsWith("## Functions\n"), man);
        assertTrue(man.contains("- `write(path: string, mode: number | undefined, data: string): void`, "
            + "`write(path: string, data: string): void`: Write data.\n"), man);
    }

    @Test
    void lua_stubs(@TempDir Path dir) throws IOException {
        var out = dir.resolve("out");
        assertTrue(runDoclet(dir, "SampleAPI", FIXTURE, ApiDoclet.class, out, List.of("-language", "lua")), "the doclet runs");

        var module = Files.readString(out.resolve("internal/sample.lua"));
        assertTrue(module.startsWith("---@meta internal/sample\n"), module);
        for (var lines : List.of(
            // Java overloads are definitions of their own, which LuaLS takes as overloads in a ---@meta file.
            "---@param text string\n---@return string\nfunction sample.pick(text) end\n",
            "---@param number number\n---@return string\nfunction sample.pick(number) end\n",
            "---@param path string\n---@param mode number|nil\n---@param data string\n---@overload fun(path: string, data: string)\n"
                + "function sample.write(path, mode, data) end\n",
            "---@param label string\n---@param ... number\n---@return number\nfunction sample.sum(label, ...) end\n",
            "---@param done fun(value: string)\nfunction sample.later(done) end\n",
            "---@param choice? \"a\"|\"b\"|Options\nfunction sample.choose(choice) end\n",
            "---@param payload string\nfunction sample.send(payload) end\n",
            "---@param mode? \"x\"|nil\nfunction sample.tag(mode) end\n"
        )) {
            assertTrue(module.contains(lines), () -> "missing\n" + lines + "in\n" + module);
        }
        assertTrue(module.endsWith("\nreturn sample\n"), module);
        assertEquals("---@meta\n\n---@class Options\n---@field flag? boolean\n", Files.readString(out.resolve("Options.lua")));
    }

    private static final String KEYWORD = """
        package fixture;

        @interface ScriptName { String language(); String[] value(); }
        @interface ScriptFunction { String[] value() default {}; ScriptName[] names() default {}; }

        /** @cc.module internal/keyword */
        public class KeywordAPI {
            /** Close it. */
            @ScriptFunction(names = @ScriptName(language = "lua", value = "close"))
            public final void end() {}
        %s}
        """;

    @Test
    void a_lua_keyword_needs_a_lua_name(@TempDir Path dir) throws IOException {
        var out = dir.resolve("out");
        assertTrue(runDoclet(dir, "KeywordAPI", KEYWORD.formatted(""), ApiDoclet.class, out, List.of("-language", "lua")),
            "the doclet runs");
        var module = Files.readString(out.resolve("internal/keyword.lua"));
        assertTrue(module.contains("\nfunction keyword.close() end\n"), module);
        assertFalse(module.contains("end()"), module);

        var unnamed = KEYWORD.formatted("""
                /** Again. */
                @ScriptFunction("repeat")
                public final void again() {}
            """);
        assertFalse(runDoclet(dir.resolve("unnamed"), "KeywordAPI", unnamed, ApiDoclet.class, dir.resolve("out2"),
            List.of("-language", "lua")), "a keyword without a Lua name fails the run");
    }
}
