// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The single-byte encodings: ISO-8859-1 ("binary strings": byte {@code n} is the code unit {@code n}, as Node's
 * {@code latin1} and {@code atob}/{@code btoa} treat them) and windows-1252, which is what the WHATWG Encoding
 * Standard decodes the labels {@code latin1}, {@code iso-8859-1}, {@code ascii}, {@code us-ascii}, … as.
 */
public final class SingleByte {
    /** The characters of windows-1252's 0x80–0x9F; the five unassigned bytes decode to the C1 control of that value. */
    private static final char[] WINDOWS_1252_HIGH = {
        '€', '\u0081', '‚', 'ƒ', '„', '…', '†', '‡',
        'ˆ', '‰', 'Š', '‹', 'Œ', '\u008D', 'Ž', '\u008F',
        '\u0090', '‘', '’', '“', '”', '•', '–', '—',
        '˜', '™', 'š', '›', 'œ', '\u009D', 'ž', 'Ÿ',
    };

    private static final char REPLACEMENT_BYTE = '?';

    private SingleByte() {
    }

    /** Decode ISO-8859-1: every byte becomes the code unit of the same value. */
    public static String decodeLatin1(byte[] bytes, int offset, int length) {
        return new String(bytes, offset, length, StandardCharsets.ISO_8859_1);
    }

    /** Decode the remaining bytes of a buffer as ISO-8859-1, without consuming it. */
    public static String decodeLatin1(ByteBuffer bytes) {
        return StandardCharsets.ISO_8859_1.decode(bytes.duplicate()).toString();
    }

    /**
     * Encode ISO-8859-1 the way Node's {@code latin1} does: the low byte of each code unit (so this is lossy above
     * U+00FF).
     */
    public static byte[] encodeLatin1(CharSequence text) {
        var out = new byte[text.length()];
        for (var i = 0; i < out.length; i++) out[i] = (byte) text.charAt(i);
        return out;
    }

    /** Decode windows-1252 as the WHATWG Encoding Standard defines it. */
    public static String decodeWindows1252(byte[] bytes, int offset, int length) {
        var out = new char[length];
        for (var i = 0; i < length; i++) {
            var b = bytes[offset + i] & 0xFF;
            out[i] = b >= 0x80 && b <= 0x9F ? WINDOWS_1252_HIGH[b - 0x80] : (char) b;
        }
        return new String(out);
    }

    /** Decode the remaining bytes of a buffer as windows-1252, without consuming it. */
    public static String decodeWindows1252(ByteBuffer bytes) {
        var start = bytes.position();
        var length = bytes.remaining();
        var out = new char[length];
        for (var i = 0; i < length; i++) {
            var b = bytes.get(start + i) & 0xFF;
            out[i] = b >= 0x80 && b <= 0x9F ? WINDOWS_1252_HIGH[b - 0x80] : (char) b;
        }
        return new String(out);
    }

    /**
     * Encode windows-1252. A code point it has no byte for (including every code point above U+FFFF, which counts
     * once) becomes {@code ?}.
     */
    public static byte[] encodeWindows1252(CharSequence text) {
        var out = new byte[text.length()];
        var n = 0;
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            if (c < 0x80 || c >= 0xA0 && c <= 0xFF) {
                out[n++] = (byte) c;
            } else {
                var index = indexOfHigh(c);
                if (index >= 0) {
                    out[n++] = (byte) (0x80 + index);
                } else {
                    if (Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) i++;
                    out[n++] = (byte) REPLACEMENT_BYTE;
                }
            }
        }
        return n == out.length ? out : Arrays.copyOf(out, n);
    }

    private static int indexOfHigh(char c) {
        for (var i = 0; i < WINDOWS_1252_HIGH.length; i++) {
            if (WINDOWS_1252_HIGH[i] == c) return i;
        }
        return -1;
    }
}
