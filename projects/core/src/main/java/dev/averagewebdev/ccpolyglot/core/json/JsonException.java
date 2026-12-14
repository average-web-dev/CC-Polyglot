// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.json;

import java.io.Serial;

/**
 * A document that is not JSON, or a value that cannot be written as JSON.
 */
public final class JsonException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;

    /** Why a value could not be written. */
    public enum Kind {
        /** Not JSON (reading). */
        SYNTAX,
        /** A table or object that contains itself. */
        CYCLE,
        /** Anything else that has no JSON form. */
        VALUE,
    }

    private final Kind kind;
    private final int offset;
    private final int line;
    private final int column;

    JsonException(String message, int offset, int line, int column) {
        super(message, null, false, false);
        kind = Kind.SYNTAX;
        this.offset = offset;
        this.line = line;
        this.column = column;
    }

    public JsonException(Kind kind, String message) {
        super(message, null, false, false);
        this.kind = kind;
        offset = line = column = -1;
    }

    public Kind kind() {
        return kind;
    }

    /** The byte offset (from 0) of the character that made the document invalid; -1 when writing. */
    public int offset() {
        return offset;
    }

    /** The line of that character, from 1. */
    public int line() {
        return line;
    }

    /** Its column, in characters from 1. */
    public int column() {
        return column;
    }
}
