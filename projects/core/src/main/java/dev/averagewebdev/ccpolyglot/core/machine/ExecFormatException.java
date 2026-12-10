// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import java.io.Serial;

/**
 * A program cannot be run: its shebang line names no installed language ({@code ENOEXEC}, "exec format error").
 */
public final class ExecFormatException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;

    private final String path;

    /**
     * @param path     The program.
     * @param shebang  Its shebang line.
     */
    public ExecFormatException(String path, String shebang) {
        super("ENOEXEC: exec format error, " + path + " (" + shebang + ")");
        this.path = path;
    }

    /** The program that cannot be run. */
    public String path() {
        return path;
    }
}
