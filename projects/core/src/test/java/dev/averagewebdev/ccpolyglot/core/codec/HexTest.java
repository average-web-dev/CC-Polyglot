// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HexTest {
    @Test
    void encodesLowerCase() {
        assertEquals("", Hex.encode(new byte[0], 0, 0));
        assertEquals("00ff7a80", Hex.encode(new byte[]{ 0, -1, 0x7A, -128 }, 0, 4));
        assertEquals("ff7a", Hex.encode(new byte[]{ 0, -1, 0x7A, -128 }, 1, 2));
    }

    @Test
    void encodesTheRemainingBytesOfABufferWithoutConsumingIt() {
        var buffer = java.nio.ByteBuffer.wrap(new byte[]{ 0, -1, 0x7A, -128 }).asReadOnlyBuffer();
        buffer.position(1);
        assertEquals("ff7a80", Hex.encode(buffer));
        assertEquals(1, buffer.position());
    }

    @Test
    void decodesEitherCase() throws CodecException {
        assertArrayEquals(new byte[0], Hex.decode(""));
        assertArrayEquals(new byte[]{ 0, -1, 0x7A, -85 }, Hex.decode("00fF7aAb"));
    }

    @Test
    void roundTripsEveryByte() throws CodecException {
        var all = new byte[256];
        for (var i = 0; i < 256; i++) all[i] = (byte) i;
        assertArrayEquals(all, Hex.decode(Hex.encode(all, 0, all.length)));
    }

    @Test
    void rejectsMalformedInput() {
        assertEquals("ERR_INVALID_HEX", assertThrows(CodecException.class, () -> Hex.decode("abc")).code());
        assertThrows(CodecException.class, () -> Hex.decode("zz"));
        assertThrows(CodecException.class, () -> Hex.decode("0g"));
        assertThrows(CodecException.class, () -> Hex.decode("0x"));
        assertThrows(CodecException.class, () -> Hex.decode(" 00"));
        // Full-width and Arabic-Indic digits are not hex digits.
        assertThrows(CodecException.class, () -> Hex.decode("００"));
        assertThrows(CodecException.class, () -> Hex.decode("٣٣"));
    }
}
