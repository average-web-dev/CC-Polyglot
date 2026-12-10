// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import dev.averagewebdev.ccpolyglot.lang.js.types.TypeScriptBackend;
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
import java.util.Set;

/**
 * A javadoc {@link Doclet} that builds the neutral type model of the script API ({@link ModelBuilder}) and renders it
 * with the TypeScript backend ({@link TypeScriptBackend}): {@code .d.ts} declarations and the reference parts of the
 * module man pages, written to the output directory ({@code -d}, {@code build/types/js}). Fails when the backend cannot
 * type something precisely.
 */
public class ApiDoclet implements Doclet {
    private Reporter reporter;
    private Path outputDir = Path.of("build/types/js");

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
        // Accept (and ignore) the standard-doclet flags Gradle's Javadoc task always emits.
        return Set.of(
            output,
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
        var output = TypeScriptBackend.render(model);
        for (var problem : output.problems()) reporter.print(Diagnostic.Kind.ERROR, problem.element(), problem.message());
        try {
            for (var file : output.files().entrySet()) {
                var path = outputDir.resolve(file.getKey());
                Files.createDirectories(path.getParent());
                Files.writeString(path, file.getValue());
            }
        } catch (IOException e) {
            reporter.print(Diagnostic.Kind.ERROR, "Cannot write the types: " + e.getMessage());
            return false;
        }
        return output.problems().isEmpty();
    }
}
