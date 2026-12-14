// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.tty.LineEditor;
import org.jspecify.annotations.Nullable;

/**
 * The engine-internal {@code internal/lineeditor} module: readline's line editor ({@link LineEditor}), shared by the
 * ROM's {@code readline} of every language (Q21 of 20.L). Plain computation, none blocks.
 * <p>
 * The types are hand-written in {@code types/lineeditor.d.ts}, not generated.
 */
public class LineEditorAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/lineeditor" };
    }

    /**
     * How an editor starts.
     *
     * @param prompt    The prompt (default {@code "> "}).
     * @param columns   The output's width (default none).
     * @param tabSize   How many columns a tab stop is (default 8).
     * @param crlfDelay How long, in milliseconds, {@code \r} and {@code \n} count as one line ending (at least 100).
     */
    public record Options(
        @Nullable String prompt, @Nullable Integer columns, @Nullable Integer tabSize, @Nullable Integer crlfDelay
    ) {
    }

    /**
     * Make a line editor.
     *
     * @param options How it starts.
     * @return The editor.
     */
    @ScriptFunction
    public final LineEditor create(Options options) {
        return new LineEditor(
            options.prompt() == null ? "> " : options.prompt(),
            options.columns() == null ? 0 : options.columns(),
            options.tabSize() == null ? 8 : options.tabSize(),
            options.crlfDelay() == null ? 0 : options.crlfDelay()
        );
    }
}
