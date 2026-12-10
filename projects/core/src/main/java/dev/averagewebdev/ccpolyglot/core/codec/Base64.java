// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import java.util.Arrays;

/**
 * Base64 and base64url, with the decoding rules of both web standards:
 * <ul>
 *     <li>{@link #decodeForgiving} is the WHATWG Infra "forgiving-base64 decode" that {@code atob} uses;</li>
 *     <li>{@link #decode} is the ES2026 {@code Uint8Array.fromBase64} / {@code setFromBase64} algorithm with its
 *     {@link LastChunk} modes.</li>
 * </ul>
 */
public final class Base64 {
    private static final char[] STANDARD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
    private static final char[] URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();
    private static final byte[] STANDARD_INDEX = index(STANDARD);
    private static final byte[] URL_INDEX = index(URL);

    /** How a final chunk of two or three characters is handled by {@link #decode}. */
    public enum LastChunk {
        /** Padding is optional; a partial chunk is decoded and excess bits are ignored. */
        LOOSE,
        /** Padding is required and the excess bits must be zero. */
        STRICT,
        /** A partial chunk is not decoded: decoding stops before it. */
        STOP_BEFORE_PARTIAL,
    }

    /**
     * @param bytes The decoded bytes.
     * @param read  How many characters of the input were consumed (less than its length only for
     *              {@link LastChunk#STOP_BEFORE_PARTIAL} or when {@code maxLength} was reached).
     */
    public record Decoded(byte[] bytes, int read) {
    }

    private Base64() {
    }

    private static byte[] index(char[] alphabet) {
        var index = new byte[128];
        Arrays.fill(index, (byte) -1);
        for (var i = 0; i < alphabet.length; i++) index[alphabet[i]] = (byte) i;
        return index;
    }

    /**
     * Encode bytes.
     *
     * @param url     Use the URL-safe alphabet ({@code -} and {@code _}).
     * @param padding Whether to pad with {@code =} to a multiple of four characters.
     */
    public static String encode(byte[] bytes, int offset, int length, boolean url, boolean padding) {
        var alphabet = url ? URL : STANDARD;
        var full = length / 3;
        var rest = length - full * 3;
        var out = new char[full * 4 + (rest == 0 ? 0 : padding ? 4 : rest + 1)];
        var n = 0;
        var i = offset;
        for (var k = 0; k < full; k++) {
            var v = (bytes[i] & 0xFF) << 16 | (bytes[i + 1] & 0xFF) << 8 | bytes[i + 2] & 0xFF;
            i += 3;
            out[n++] = alphabet[v >> 18];
            out[n++] = alphabet[v >> 12 & 0x3F];
            out[n++] = alphabet[v >> 6 & 0x3F];
            out[n++] = alphabet[v & 0x3F];
        }
        if (rest == 1) {
            var v = (bytes[i] & 0xFF) << 4;
            out[n++] = alphabet[v >> 6];
            out[n++] = alphabet[v & 0x3F];
            if (padding) {
                out[n++] = '=';
                out[n++] = '=';
            }
        } else if (rest == 2) {
            var v = ((bytes[i] & 0xFF) << 8 | bytes[i + 1] & 0xFF) << 2;
            out[n++] = alphabet[v >> 12];
            out[n++] = alphabet[v >> 6 & 0x3F];
            out[n++] = alphabet[v & 0x3F];
            if (padding) out[n++] = '=';
        }
        return new String(out);
    }

    /**
     * The forgiving-base64 decode of the WHATWG Infra Standard ({@code atob}): ASCII whitespace is dropped, one or two
     * trailing {@code =} are optional if the length is then a multiple of four, only the standard alphabet is
     * accepted, and leftover bits are ignored.
     *
     * @throws CodecException If the input is not valid.
     */
    public static byte[] decodeForgiving(CharSequence text) throws CodecException {
        var chars = new char[text.length()];
        var length = 0;
        for (var i = 0; i < chars.length; i++) {
            var c = text.charAt(i);
            if (!isAsciiWhitespace(c)) chars[length++] = c;
        }

        if (length % 4 == 0) {
            if (length > 0 && chars[length - 1] == '=') length--;
            if (length > 0 && chars[length - 1] == '=') length--;
        }
        if (length % 4 == 1) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly encoded");

        var out = new byte[length * 3 / 4];
        var n = 0;
        var acc = 0;
        var bits = 0;
        for (var i = 0; i < length; i++) {
            var v = valueOf(chars[i], false);
            if (v < 0) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded contains invalid characters");
            acc = acc << 6 | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                out[n++] = (byte) (acc >> bits);
                acc &= (1 << bits) - 1;
            }
        }
        return out;
    }

    /**
     * The ES2026 {@code FromBase64} algorithm.
     *
     * @param text      The text.
     * @param url       Use the base64url alphabet instead of the standard one (the other's characters are errors).
     * @param lastChunk How to treat a final chunk of two or three characters.
     * @param maxLength The most bytes to produce; decoding stops at the last complete chunk that fits. Use
     *                  {@link Integer#MAX_VALUE} for no limit.
     * @return The bytes and how much of {@code text} was read.
     * @throws CodecException If the input is not valid.
     */
    public static Decoded decode(CharSequence text, boolean url, LastChunk lastChunk, int maxLength) throws CodecException {
        var length = text.length();
        var out = new byte[Math.min(maxLength, (int) Math.min(Integer.MAX_VALUE, (long) length * 3 / 4 + 3))];
        var written = 0;
        var read = 0;
        var chunk = new int[4];
        var chunkLength = 0;
        var index = 0;

        if (maxLength == 0) return new Decoded(new byte[0], 0);

        while (true) {
            index = skipWhitespace(text, index);
            if (index == length) {
                if (chunkLength > 0) {
                    if (lastChunk == LastChunk.STOP_BEFORE_PARTIAL) return new Decoded(Arrays.copyOf(out, written), read);
                    if (lastChunk == LastChunk.LOOSE) {
                        if (chunkLength == 1) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly encoded");
                        written = decodeChunk(chunk, chunkLength, out, written, false);
                    } else {
                        throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly padded");
                    }
                }
                return new Decoded(Arrays.copyOf(out, written), length);
            }

            var c = text.charAt(index++);
            if (c == '=') {
                if (chunkLength < 2) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly encoded");
                index = skipWhitespace(text, index);
                if (chunkLength == 2) {
                    if (index == length) {
                        if (lastChunk == LastChunk.STOP_BEFORE_PARTIAL) return new Decoded(Arrays.copyOf(out, written), read);
                        throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly padded");
                    }
                    if (text.charAt(index) == '=') index = skipWhitespace(text, index + 1);
                }
                if (index < length) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded is not correctly encoded");
                written = decodeChunk(chunk, chunkLength, out, written, lastChunk == LastChunk.STRICT);
                return new Decoded(Arrays.copyOf(out, written), length);
            }

            var v = valueOf(c, url);
            if (v < 0) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded contains invalid characters");

            // The chunk would not fit completely into what is left.
            var remaining = maxLength - written;
            if (remaining == 1 && chunkLength == 2 || remaining == 2 && chunkLength == 3) {
                return new Decoded(Arrays.copyOf(out, written), read);
            }

            chunk[chunkLength++] = v;
            if (chunkLength == 4) {
                written = decodeChunk(chunk, 4, out, written, false);
                chunkLength = 0;
                read = index;
                if (written == maxLength) return new Decoded(Arrays.copyOf(out, written), read);
            }
        }
    }

    private static int decodeChunk(int[] chunk, int chunkLength, byte[] out, int written, boolean throwOnExtraBits) throws CodecException {
        switch (chunkLength) {
            case 2 -> {
                if (throwOnExtraBits && (chunk[1] & 0xF) != 0) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded has non-zero padding bits");
                out[written++] = (byte) (chunk[0] << 2 | chunk[1] >> 4);
            }
            case 3 -> {
                if (throwOnExtraBits && (chunk[2] & 0x3) != 0) throw new CodecException(CodecException.INVALID_BASE64, "The string to be decoded has non-zero padding bits");
                out[written++] = (byte) (chunk[0] << 2 | chunk[1] >> 4);
                out[written++] = (byte) (chunk[1] << 4 | chunk[2] >> 2);
            }
            default -> {
                out[written++] = (byte) (chunk[0] << 2 | chunk[1] >> 4);
                out[written++] = (byte) (chunk[1] << 4 | chunk[2] >> 2);
                out[written++] = (byte) (chunk[2] << 6 | chunk[3]);
            }
        }
        return written;
    }

    private static int valueOf(char c, boolean url) {
        return c < 128 ? (url ? URL_INDEX : STANDARD_INDEX)[c] : -1;
    }

    private static int skipWhitespace(CharSequence text, int index) {
        while (index < text.length() && isAsciiWhitespace(text.charAt(index))) index++;
        return index;
    }

    /** ASCII whitespace as the Infra Standard defines it: tab, line feed, form feed, carriage return, space. */
    private static boolean isAsciiWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r';
    }
}
