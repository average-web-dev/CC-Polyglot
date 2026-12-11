// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import java.nio.ByteBuffer;

/** Hexadecimal, as {@code Uint8Array.prototype.toHex} / {@code Uint8Array.fromHex} (ES2026) define it. */
public final class Hex {
    private static final char[] DIGITS = "0123456789abcdef".toCharArray();

    private Hex() {
    }

    /** Encode the remaining bytes of a buffer as lower-case hex, without consuming it. */
    public static String encode(ByteBuffer bytes) {
        var start = bytes.position();
        var length = bytes.remaining();
        var out = new char[length * 2];
        for (var i = 0; i < length; i++) {
            var b = bytes.get(start + i);
            out[i * 2] = DIGITS[(b & 0xFF) >> 4];
            out[i * 2 + 1] = DIGITS[b & 0xF];
        }
        return new String(out);
    }

    /** Encode bytes as lower-case hex. */
    public static String encode(byte[] bytes, int offset, int length) {
        var out = new char[length * 2];
        for (var i = 0; i < length; i++) {
            var b = bytes[offset + i];
            out[i * 2] = DIGITS[(b & 0xFF) >> 4];
            out[i * 2 + 1] = DIGITS[b & 0xF];
        }
        return new String(out);
    }

    /**
     * Decode hex digits of either case.
     *
     * @throws CodecException If the length is odd or a character is not a hex digit.
     */
    public static byte[] decode(CharSequence text) throws CodecException {
        var length = text.length();
        if ((length & 1) != 0) throw new CodecException(CodecException.INVALID_HEX, "Hex string must have an even number of characters");

        var out = new byte[length / 2];
        for (var i = 0; i < out.length; i++) {
            var hi = Character.digit(text.charAt(i * 2), 16);
            var lo = Character.digit(text.charAt(i * 2 + 1), 16);
            // Character.digit also accepts non-ASCII digits (full-width forms, …).
            if (hi < 0 || lo < 0 || !isAscii(text.charAt(i * 2)) || !isAscii(text.charAt(i * 2 + 1))) {
                throw new CodecException(CodecException.INVALID_HEX, "Invalid hex digit at position " + (hi < 0 || !isAscii(text.charAt(i * 2)) ? i * 2 : i * 2 + 1));
            }
            out[i] = (byte) (hi << 4 | lo);
        }
        return out;
    }

    private static boolean isAscii(char c) {
        return c < 0x80;
    }
}
