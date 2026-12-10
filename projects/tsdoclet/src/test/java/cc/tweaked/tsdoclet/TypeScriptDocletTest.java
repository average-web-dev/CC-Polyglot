// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.tsdoclet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The TS forms of declared signatures (#82): overloads, unions, {@code @Skippable} parameters, varargs, callbacks and
 * options records. The fixture declares its own annotations: the doclet matches them by simple name.
 */
class TypeScriptDocletTest {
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

            /** Pick a text. */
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

    @Test
    void declared_signatures_become_overloads(@TempDir Path dir) throws IOException {
        var source = dir.resolve("src/fixture/SampleAPI.java");
        Files.createDirectories(source.getParent());
        Files.writeString(source, FIXTURE);
        var out = dir.resolve("out");

        var tool = ToolProvider.getSystemDocumentationTool();
        var files = tool.getStandardFileManager(null, null, null);
        var task = tool.getTask(null, files, null, TypeScriptDoclet.class,
            List.of("-d", out.toString(), "-quiet"), files.getJavaFileObjects(source));
        assertTrue(task.call(), "the doclet runs");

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
    }
}
