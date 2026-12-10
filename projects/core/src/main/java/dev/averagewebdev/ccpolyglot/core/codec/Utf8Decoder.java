// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

/**
 * The UTF-8 decoder of the WHATWG Encoding Standard, as behind {@code TextDecoder}.
 * <p>
 * Every maximal ill-formed subsequence becomes one U+FFFD (or a {@link CodecException} when {@code fatal}); a
 * leading byte order mark is dropped unless {@code ignoreBOM} is set. With {@code stream = true} an incomplete
 * sequence at the end of a chunk is kept for the next call. An instance holds the state of one stream and is not
 * thread-safe.
 */
public final class Utf8Decoder {
    private static final char REPLACEMENT = '�';

    private final boolean fatal;
    private final boolean ignoreBom;

    // The sequence being decoded: the code point so far, the continuation bytes seen and still needed, and the range
    // the next continuation byte must lie in (narrowed after E0, ED, F0 and F4 so that overlong forms, surrogates
    // and values above U+10FFFF are rejected at the earliest byte).
    private int codePoint;
    private int bytesSeen;
    private int bytesNeeded;
    private int lower = 0x80;
    private int upper = 0xBF;

    private boolean bomSeen;

    public Utf8Decoder(boolean fatal, boolean ignoreBom) {
        this.fatal = fatal;
        this.ignoreBom = ignoreBom;
    }

    /** Whether a sequence is waiting for more bytes. */
    public boolean isPending() {
        return bytesNeeded != 0;
    }

    /** Forget any pending sequence and start a new stream (the BOM is looked for again). */
    public void reset() {
        codePoint = bytesSeen = bytesNeeded = 0;
        lower = 0x80;
        upper = 0xBF;
        bomSeen = false;
    }

    /**
     * Decode a whole buffer, as {@code new TextDecoder().decode(bytes)} does.
     *
     * @param bytes The bytes.
     * @return The text.
     * @throws CodecException If {@code fatal} and the input is not valid UTF-8.
     */
    public static String decode(byte[] bytes, boolean fatal, boolean ignoreBom) throws CodecException {
        return new Utf8Decoder(fatal, ignoreBom).decode(bytes, 0, bytes.length, false);
    }

    /**
     * Decode a chunk.
     *
     * @param bytes  The bytes.
     * @param offset The first byte.
     * @param length The number of bytes.
     * @param stream Whether more chunks follow. If not, an incomplete sequence at the end is an error and the decoder
     *               is reset afterwards.
     * @return The text of this chunk.
     * @throws CodecException If {@code fatal} and the input is not valid UTF-8. The decoder is reset.
     */
    public String decode(byte[] bytes, int offset, int length, boolean stream) throws CodecException {
        var out = new StringBuilder(length);
        var end = offset + length;
        var i = offset;

        try {
            while (i < end) {
                if (bytesNeeded == 0) {
                    // Fast path for ASCII runs.
                    while (i < end && bytes[i] >= 0) out.append((char) bytes[i++]);
                    if (i == end) break;
                }

                var b = bytes[i] & 0xFF;
                if (bytesNeeded == 0) {
                    i++;
                    if (b >= 0xC2 && b <= 0xDF) {
                        bytesNeeded = 1;
                        codePoint = b & 0x1F;
                    } else if (b >= 0xE0 && b <= 0xEF) {
                        if (b == 0xE0) lower = 0xA0;
                        if (b == 0xED) upper = 0x9F;
                        bytesNeeded = 2;
                        codePoint = b & 0xF;
                    } else if (b >= 0xF0 && b <= 0xF4) {
                        if (b == 0xF0) lower = 0x90;
                        if (b == 0xF4) upper = 0x8F;
                        bytesNeeded = 3;
                        codePoint = b & 0x7;
                    } else {
                        error(out);
                    }
                } else if (b < lower || b > upper) {
                    // Not consumed: it starts the next sequence (or is an error of its own).
                    clearSequence();
                    error(out);
                } else {
                    i++;
                    lower = 0x80;
                    upper = 0xBF;
                    codePoint = codePoint << 6 | b & 0x3F;
                    if (++bytesSeen == bytesNeeded) {
                        var cp = codePoint;
                        clearSequence();
                        out.appendCodePoint(cp);
                    }
                }
            }

            if (!stream && bytesNeeded != 0) {
                clearSequence();
                error(out);
            }
        } catch (CodecException e) {
            reset();
            throw e;
        }

        var result = out;
        if (!ignoreBom && !bomSeen && !result.isEmpty()) {
            bomSeen = true;
            if (result.charAt(0) == '﻿') result.deleteCharAt(0);
        }
        if (!stream) reset();
        return result.toString();
    }

    private void clearSequence() {
        codePoint = bytesSeen = bytesNeeded = 0;
        lower = 0x80;
        upper = 0xBF;
    }

    private void error(StringBuilder out) throws CodecException {
        if (fatal) throw new CodecException(CodecException.INVALID_ENCODED_DATA, "The encoded data was not valid for encoding utf-8");
        out.append(REPLACEMENT);
    }
}
