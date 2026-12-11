// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import dev.averagewebdev.ccpolyglot.lang.js.types.TypeScriptBackend;
import dev.averagewebdev.ccpolyglot.lang.lua.types.LuaBackend;
import jdk.javadoc.doclet.Doclet;
import jdk.javadoc.doclet.DocletEnvironment;
import jdk.javadoc.doclet.Reporter;

import javax.lang.model.SourceVersion;
import javax.lang.model.util.ElementFilter;
import javax.tools.Diagnostic;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A javadoc {@link Doclet} that builds the neutral type model of the script API ({@link ModelBuilder}) and renders it
 * with one language's backend ({@code -language}, {@code js} by default), written to the output directory ({@code -d},
 * {@code build/types/<language>}): the TypeScript backend ({@link TypeScriptBackend}) writes {@code .d.ts}
 * declarations and the reference parts of the module man pages, and fails when it cannot type something precisely;
 * the Lua backend ({@link LuaBackend}) writes LuaLS stubs, and fails on a name that is a Lua keyword.
 */
public class ApiDoclet implements Doclet {
    private Reporter reporter;
    private Path outputDir = Path.of("build/types/js");
    private String language = TypeScriptBackend.LANGUAGE;

    @Override
    public void init(Locale locale, Reporter reporter) {
        this.reporter = reporter;
    }

    @Override
    public String getName() {
        return "CC: Polyglot API";
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latest();
    }

    @Override
    public Set<? extends Option> getSupportedOptions() {
        Option output = new BasicOption(1, List.of("-d", "--output-directory")) {
            @Override
            public boolean process(String option, List<String> arguments) {
                outputDir = Path.of(arguments.get(0));
                return true;
            }
        };
        Option language = new BasicOption(1, List.of("-language", "--language")) {
            @Override
            public boolean process(String option, List<String> arguments) {
                ApiDoclet.this.language = arguments.get(0);
                return true;
            }
        };
        // Accept (and ignore) the standard-doclet flags Gradle's Javadoc task always emits.
        return Set.of(
            output,
            language,
            new BasicOption(1, List.of("-windowtitle")),
            new BasicOption(1, List.of("-doctitle")),
            new BasicOption(1, List.of("-header")),
            new BasicOption(1, List.of("-footer")),
            new BasicOption(1, List.of("-bottom")),
            new BasicOption(1, List.of("-charset")),
            new BasicOption(1, List.of("-docencoding")),
            new BasicOption(1, List.of("-encoding")),
            new BasicOption(0, List.of("-notimestamp")),
            new BasicOption(0, List.of("-use")),
            new BasicOption(0, List.of("-author")),
            new BasicOption(0, List.of("-version")));
    }

    /** An {@link Option} that accepts a fixed number of arguments and, by default, ignores them. */
    private static class BasicOption implements Option {
        private final int args;
        private final List<String> names;

        BasicOption(int args, List<String> names) {
            this.args = args;
            this.names = names;
        }

        @Override
        public int getArgumentCount() {
            return args;
        }

        @Override
        public String getDescription() {
            return "";
        }

        @Override
        public Kind getKind() {
            return Kind.STANDARD;
        }

        @Override
        public List<String> getNames() {
            return names;
        }

        @Override
        public String getParameters() {
            return "";
        }

        @Override
        public boolean process(String option, List<String> arguments) {
            return true;
        }
    }

    @Override
    public boolean run(DocletEnvironment env) {
        var model = new ModelBuilder(env.getDocTrees(), env.getElementUtils())
            .build(ElementFilter.typesIn(env.getIncludedElements()));
        Map<String, String> files;
        var ok = true;
        switch (language) {
            case TypeScriptBackend.LANGUAGE -> {
                var output = TypeScriptBackend.render(model);
                for (var problem : output.problems()) reporter.print(Diagnostic.Kind.ERROR, problem.element(), problem.message());
                files = output.files();
                ok = output.problems().isEmpty();
            }
            case LuaBackend.LANGUAGE -> {
                var output = LuaBackend.render(model);
                for (var problem : output.problems()) reporter.print(Diagnostic.Kind.ERROR, problem.element(), problem.message());
                files = output.files();
                ok = output.problems().isEmpty();
            }
            default -> {
                reporter.print(Diagnostic.Kind.ERROR, "No backend for the language " + language);
                return false;
            }
        }
        try {
            for (var file : files.entrySet()) {
                var path = outputDir.resolve(file.getKey());
                Files.createDirectories(path.getParent());
                Files.writeString(path, file.getValue());
            }
        } catch (IOException e) {
            reporter.print(Diagnostic.Kind.ERROR, "Cannot write the types: " + e.getMessage());
            return false;
        }
        return ok;
    }
}
