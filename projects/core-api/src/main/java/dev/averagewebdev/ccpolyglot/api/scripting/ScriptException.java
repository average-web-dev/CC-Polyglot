// Copyright Daniel Ratcliffe, 2011-2022. This API may be redistributed unmodified and in full only.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An error raised by native code to the calling script. It carries a neutral {@link ScriptError}, which the
 * script's language binding turns into its language's error.
 */
public class ScriptException extends Exception {
    @Serial
    private static final long serialVersionUID = -6136063076818512651L;

    @SuppressWarnings("serial") // ScriptError holds only immutable values; not serialised in practice.
    private final ScriptError error;

    /**
     * An error of kind {@link ScriptError.Kind#GENERAL}.
     *
     * @param message The error message.
     */
    public ScriptException(@Nullable String message) {
        this(ScriptError.of(ScriptError.Kind.GENERAL, message == null ? "Unknown error" : message));
    }

    /**
     * An error of kind {@link ScriptError.Kind#GENERAL} with a code and fields: {@code properties}' {@code code}
     * entry is the {@linkplain ScriptError#code() code}, every other entry a field.
     *
     * @param message    The error message.
     * @param properties The code ({@code "ENOENT"}) and fields ({@code path}). Values should be strings, numbers or
     *                   booleans.
     */
    public ScriptException(@Nullable String message, Map<String, ?> properties) {
        this(fromProperties(message == null ? "Unknown error" : message, properties));
    }

    /**
     * An error of the given structure.
     *
     * @param error The error.
     */
    public ScriptException(ScriptError error) {
        super(error.message());
        this.error = error;
    }

    private static ScriptError fromProperties(String message, Map<String, ?> properties) {
        String code = null;
        var fields = new LinkedHashMap<String, ScriptValue>();
        for (var entry : properties.entrySet()) {
            if (entry.getKey().equals("code") && entry.getValue() != null) {
                code = entry.getValue().toString();
                continue;
            }
            ScriptValue value;
            try {
                value = ScriptValue.from(entry.getValue());
            } catch (ScriptException e) {
                value = Text.of(String.valueOf(entry.getValue()));
            }
            fields.put(entry.getKey(), value);
        }
        return new ScriptError(ScriptError.Kind.GENERAL, code, message, fields);
    }

    /**
     * The neutral structure of this error.
     *
     * @return The error.
     */
    public ScriptError getError() {
        return error;
    }
}
