// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

/**
 * UTF-8 encoding as {@code TextEncoder} does it: a string is a sequence of UTF-16 code units, and a lone surrogate
 * becomes U+FFFD. Decoding lives in {@link Utf8Decoder}.
 */
public final class Utf8 {
    private Utf8() {
    }

    /**
     * Encode a string.
     *
     * @param text The string.
     * @return Its UTF-8 bytes.
     */
    public static byte[] encode(CharSequence text) {
        return encode(text, encodedLength(text));
    }

    /**
     * The number of bytes {@link #encode} produces for a string.
     *
     * @param text The string.
     * @return The length in bytes.
     */
    public static long encodedLength(CharSequence text) {
        var length = text.length();
        long n = 0;
        for (var i = 0; i < length; i++) {
            var c = text.charAt(i);
            if (c < 0x80) {
                n++;
            } else if (c < 0x800) {
                n += 2;
            } else if (Character.isHighSurrogate(c) && i + 1 < length && Character.isLowSurrogate(text.charAt(i + 1))) {
                n += 4;
                i++;
            } else {
                n += 3;
            }
        }
        return n;
    }

    /**
     * Encode a string whose encoded length is already known.
     *
     * @param text   The string.
     * @param length Its {@link #encodedLength(CharSequence) encoded length}.
     * @return Its UTF-8 bytes.
     */
    public static byte[] encode(CharSequence text, long length) {
        var out = new byte[Math.toIntExact(length)];
        var n = 0;
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);

            if (c < 0x80) {
                out[n++] = (byte) c;
            } else if (c < 0x800) {
                out[n++] = (byte) (0xC0 | c >> 6);
                out[n++] = (byte) (0x80 | c & 0x3F);
            } else if (Character.isSurrogate(c)) {
                if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                    var cp = Character.toCodePoint(c, text.charAt(++i));
                    out[n++] = (byte) (0xF0 | cp >> 18);
                    out[n++] = (byte) (0x80 | cp >> 12 & 0x3F);
                    out[n++] = (byte) (0x80 | cp >> 6 & 0x3F);
                    out[n++] = (byte) (0x80 | cp & 0x3F);
                } else {
                    out[n++] = (byte) 0xEF;
                    out[n++] = (byte) 0xBF;
                    out[n++] = (byte) 0xBD;
                }
            } else {
                out[n++] = (byte) (0xE0 | c >> 12);
                out[n++] = (byte) (0x80 | c >> 6 & 0x3F);
                out[n++] = (byte) (0x80 | c & 0x3F);
            }
        }
        return out;
    }
}
