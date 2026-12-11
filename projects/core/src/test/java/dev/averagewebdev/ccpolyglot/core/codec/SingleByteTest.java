// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SingleByteTest {
    private static byte[] allBytes() {
        var all = new byte[256];
        for (var i = 0; i < 256; i++) all[i] = (byte) i;
        return all;
    }

    @Test
    void latin1IsTheIdentity() {
        var all = allBytes();
        var text = SingleByte.decodeLatin1(all, 0, all.length);
        for (var i = 0; i < 256; i++) assertEquals(i, text.charAt(i));
        assertArrayEquals(all, SingleByte.encodeLatin1(text));
        assertEquals("b", SingleByte.decodeLatin1(new byte[]{ 'a', 'b', 'c' }, 1, 1));
    }

    @Test
    void bufferOverloadsDecodeTheRemainingBytes() {
        var all = allBytes();
        var buffer = java.nio.ByteBuffer.wrap(all).asReadOnlyBuffer();
        buffer.position(0x7F);
        assertEquals(SingleByte.decodeLatin1(all, 0x7F, 0x81), SingleByte.decodeLatin1(buffer));
        assertEquals(SingleByte.decodeWindows1252(all, 0x7F, 0x81), SingleByte.decodeWindows1252(buffer));
        assertEquals(0x7F, buffer.position());
    }

    @Test
    void latin1EncodingKeepsTheLowByte() {
        assertArrayEquals(new byte[]{ (byte) 0xAC, 'a' }, SingleByte.encodeLatin1("€a"));
    }

    @Test
    void windows1252DecodesTheWhatwgTable() {
        var all = allBytes();
        var text = SingleByte.decodeWindows1252(all, 0, all.length);
        for (var i = 0; i < 0x80; i++) assertEquals(i, text.charAt(i));
        for (var i = 0xA0; i < 0x100; i++) assertEquals(i, text.charAt(i));

        assertEquals('€', text.charAt(0x80));
        assertEquals('‚', text.charAt(0x82));
        assertEquals('™', text.charAt(0x99));
        assertEquals('Ÿ', text.charAt(0x9F));
        // The five unassigned bytes decode to the C1 controls of the same value.
        for (var b : new int[]{ 0x81, 0x8D, 0x8F, 0x90, 0x9D }) assertEquals(b, text.charAt(b));
    }

    @Test
    void windows1252RoundTripsEveryByteExceptTheUnassigned() {
        var all = allBytes();
        var text = SingleByte.decodeWindows1252(all, 0, all.length);
        var encoded = SingleByte.encodeWindows1252(text);
        for (var i = 0; i < 256; i++) {
            // The unassigned ones decode to C1 controls, which windows-1252 has no byte for in the encoder's index.
            if (i == 0x81 || i == 0x8D || i == 0x8F || i == 0x90 || i == 0x9D) continue;
            assertEquals(all[i], encoded[i], "byte " + i);
        }
    }

    @Test
    void windows1252ReplacesWhatItCannotEncode() {
        assertArrayEquals(new byte[]{ (byte) 0x80, (byte) 0xE9, 'a' }, SingleByte.encodeWindows1252("€éa"));
        assertArrayEquals(new byte[]{ '?', 'a' }, SingleByte.encodeWindows1252("Āa"));
        // A surrogate pair is one code point.
        assertArrayEquals(new byte[]{ '?', 'a' }, SingleByte.encodeWindows1252("😀a"));
        assertArrayEquals(new byte[0], SingleByte.encodeWindows1252(""));
    }
}
