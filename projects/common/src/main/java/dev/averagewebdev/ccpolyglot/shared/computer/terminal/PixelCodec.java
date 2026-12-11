// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.terminal;

import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * The wire format of a terminal's pixels (#91): two pixels (palette indices) per byte, deflated. A frame is sent
 * whole, at most once per tick; most frames are large areas of one colour and shrink to a few kilobytes.
 */
public final class PixelCodec {
    private PixelCodec() {
    }

    /**
     * Pack pixels for the wire.
     *
     * @param pixels The palette indices (0–15).
     * @return The packed pixels.
     */
    public static byte[] encode(byte[] pixels) {
        var packed = new byte[(pixels.length + 1) / 2];
        for (var i = 0; i < pixels.length; i++) packed[i >> 1] |= (byte) ((pixels[i] & 0xF) << ((i & 1) * 4));

        var deflater = new Deflater(Deflater.BEST_SPEED);
        try {
            deflater.setInput(packed);
            deflater.finish();
            var out = new byte[Math.max(64, packed.length / 4)];
            var length = 0;
            while (!deflater.finished()) {
                if (length == out.length) out = Arrays.copyOf(out, out.length * 2);
                length += deflater.deflate(out, length, out.length - length);
            }
            return Arrays.copyOf(out, length);
        } finally {
            deflater.end();
        }
    }

    /**
     * Unpack pixels {@link #encode} packed.
     *
     * @param data  What {@link #encode} returned.
     * @param count The number of pixels expected; data for more is an error.
     * @return The pixels.
     * @throws IllegalArgumentException If the data is malformed.
     */
    public static byte[] decode(byte[] data, int count) {
        var packed = new byte[(count + 1) / 2];
        var inflater = new Inflater();
        try {
            inflater.setInput(data);
            var length = 0;
            while (length < packed.length && !inflater.finished()) {
                var read = inflater.inflate(packed, length, packed.length - length);
                if (read == 0 && (inflater.needsInput() || inflater.needsDictionary())) break;
                length += read;
            }
            if (length != packed.length || !inflater.finished()) throw new IllegalArgumentException("Malformed pixel data");
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Malformed pixel data", e);
        } finally {
            inflater.end();
        }

        var pixels = new byte[count];
        for (var i = 0; i < count; i++) pixels[i] = (byte) ((packed[i >> 1] >> ((i & 1) * 4)) & 0xF);
        return pixels;
    }
}
