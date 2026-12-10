// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A failure of native code as a language-neutral structure. A language binding turns it into its language's error:
 * the JS binding makes a {@code TypeError} of an {@link Kind#ARGUMENT_TYPE} error and copies {@link #code()} and the
 * fields onto it; a Lua binding may render the same error as {@code bad argument #1 (number expected, got nil)}.
 * No Java class name or Java message reaches a script: unexpected Java exceptions become {@link Kind#INTERNAL}
 * errors with a fixed message.
 *
 * @param kind    What kind of failure this is.
 * @param code    A stable code a program can test, or {@code null}: a POSIX error name ({@code ENOENT},
 *                {@code EPERM}) or an {@code ERR_*} code of this mod ({@code ERR_NO_COMPASS}).
 * @param message The message.
 * @param fields  Further data, such as the {@code path} of a file error or the {@code argument}, {@code expected} and
 *                {@code actual} of an argument error.
 */
public record ScriptError(Kind kind, @Nullable String code, String message, Map<String, ScriptValue> fields) {
    /** The kinds of failure. A binding chooses its language's error class from the kind. */
    public enum Kind {
        /** A failure without a more specific kind. */
        GENERAL,
        /** An argument of the wrong type. */
        ARGUMENT_TYPE,
        /** An argument of the right type, but a value that is not allowed. */
        ARGUMENT_VALUE,
        /** A number argument outside its range. */
        ARGUMENT_RANGE,
        /** The operation is not possible in the current state (of the computer, the device or the world). */
        STATE,
        /** An input / output failure. */
        IO,
        /** The caller may not do this. */
        PERMISSION,
        /** Something named does not exist. */
        NOT_FOUND,
        /** A resource limit was reached (too large, nested too deeply, too many). */
        LIMIT,
        /** The operation is not supported here. */
        UNSUPPORTED,
        /** A bug in native code; the message says nothing about it. */
        INTERNAL,
    }

    public ScriptError {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(message, "message");
        fields = fields.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    /** An error without a code or fields. */
    public static ScriptError of(Kind kind, String message) {
        return new ScriptError(kind, null, message, Map.of());
    }

    /** An error with a code. */
    public static ScriptError of(Kind kind, String code, String message) {
        return new ScriptError(kind, code, message, Map.of());
    }

    /** A {@link Kind#STATE} error with a code: an action that failed (D9), e.g. a turtle that cannot move. */
    public static ScriptError state(String code, String message) {
        return of(Kind.STATE, code, message);
    }

    /** This error with another code. */
    public ScriptError withCode(@Nullable String code) {
        return new ScriptError(kind, code, message, fields);
    }

    /** This error with one more field. */
    public ScriptError withField(String name, ScriptValue value) {
        var copy = new LinkedHashMap<>(fields);
        copy.put(name, value);
        return new ScriptError(kind, code, message, copy);
    }

    /** Throw-ready: this error as an exception. */
    public ScriptException exception() {
        return new ScriptException(this);
    }
}
