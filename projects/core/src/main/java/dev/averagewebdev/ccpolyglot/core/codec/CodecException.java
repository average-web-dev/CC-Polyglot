// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

/**
 * Input that a codec rejects (malformed base64 or hex, invalid UTF-8 for a {@code fatal} decoder).
 * <p>
 * The engine-facing {@code internal/codec} module turns it into a script error.
 */
public final class CodecException extends Exception {
    private static final long serialVersionUID = 1L;

    /** Node's code for a {@code fatal} {@code TextDecoder} meeting invalid data. */
    public static final String INVALID_ENCODED_DATA = "ERR_ENCODING_INVALID_ENCODED_DATA";
    public static final String INVALID_BASE64 = "ERR_INVALID_BASE64";
    public static final String INVALID_HEX = "ERR_INVALID_HEX";

    private final String code;

    public CodecException(String code, String message) {
        super(message, null, false, false);
        this.code = code;
    }

    /** A machine-readable reason, set as {@code code} on the script error. */
    public String code() {
        return code;
    }
}
