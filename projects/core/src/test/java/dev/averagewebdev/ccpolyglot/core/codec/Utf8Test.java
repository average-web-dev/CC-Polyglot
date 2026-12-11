// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class Utf8Test {
    private static byte[] bytes(int... values) {
        var out = new byte[values.length];
        for (var i = 0; i < out.length; i++) out[i] = (byte) values[i];
        return out;
    }

    private static String decode(byte[] bytes) throws CodecException {
        return Utf8Decoder.decode(bytes, false, false);
    }

    @Test
    void encodesEveryLength() {
        assertArrayEquals(new byte[0], Utf8.encode(""));
        assertArrayEquals(bytes('h', 'i'), Utf8.encode("hi"));
        assertArrayEquals(bytes(0xC3, 0xA9), Utf8.encode("é"));
        assertArrayEquals(bytes(0xDF, 0xBF), Utf8.encode("߿"));
        assertArrayEquals(bytes(0xE2, 0x82, 0xAC), Utf8.encode("€"));
        assertArrayEquals(bytes(0xEF, 0xBF, 0xBF), Utf8.encode("￿"));
        assertArrayEquals(bytes(0xF0, 0x9F, 0x98, 0x80), Utf8.encode("😀"));
        assertArrayEquals(bytes(0xF4, 0x8F, 0xBF, 0xBF), Utf8.encode(new String(Character.toChars(0x10FFFF))));
    }

    @Test
    void encodedLengthMatchesTheOutput() {
        for (var text : new String[]{ "", "hi", "é€", "😀", "a\ud800b", "\udc00", "\ud83d", "\ude00\ud83d" }) {
            assertEquals(Utf8.encode(text).length, Utf8.encodedLength(text), text);
        }
    }

    @Test
    void encodesLoneSurrogatesAsReplacement() {
        var fffd = bytes(0xEF, 0xBF, 0xBD);
        assertArrayEquals(fffd, Utf8.encode("\uD800"));
        assertArrayEquals(fffd, Utf8.encode("\uDC00"));
        assertArrayEquals(concat(fffd, bytes('a')), Utf8.encode("\uD800a"));
        // A low surrogate followed by a high one: both are lone.
        assertArrayEquals(concat(fffd, fffd), Utf8.encode("\uDC00\uD800"));
        // A high surrogate at the very end.
        assertArrayEquals(concat(bytes('a'), fffd), Utf8.encode("a\uD83D"));
    }

    @Test
    void encodingMatchesTheJdkForWellFormedText() {
        var random = new Random(1);
        for (var round = 0; round < 200; round++) {
            var sb = new StringBuilder();
            for (var i = random.nextInt(60); i > 0; i--) {
                var cp = switch (random.nextInt(4)) {
                    case 0 -> random.nextInt(0x80);
                    case 1 -> 0x80 + random.nextInt(0x780);
                    case 2 -> 0x800 + random.nextInt(0xD800 - 0x800);
                    default -> 0x10000 + random.nextInt(0x100000);
                };
                sb.appendCodePoint(cp);
            }
            assertArrayEquals(sb.toString().getBytes(StandardCharsets.UTF_8), Utf8.encode(sb), sb.toString());
        }
    }

    @Test
    void decodesWellFormedText() throws CodecException {
        assertEquals("", decode(new byte[0]));
        assertEquals("hello", decode(bytes('h', 'e', 'l', 'l', 'o')));
        assertEquals("é€😀", decode(bytes(0xC3, 0xA9, 0xE2, 0x82, 0xAC, 0xF0, 0x9F, 0x98, 0x80)));
        assertEquals("퟿", decode(bytes(0xED, 0x9F, 0xBF)));
        assertEquals("", decode(bytes(0xEE, 0x80, 0x80)));
        assertEquals("𐀀", decode(bytes(0xF0, 0x90, 0x80, 0x80)));
        assertEquals("􏿿", decode(bytes(0xF4, 0x8F, 0xBF, 0xBF)));
    }

    @Test
    void replacesMaximalIllFormedSubsequences() throws CodecException {
        // The example of the Unicode standard (Table 3-8) and the WHATWG Encoding tests.
        assertEquals(
            "a���b�c��d",
            decode(bytes(0x61, 0xF1, 0x80, 0x80, 0xE1, 0x80, 0xC2, 0x62, 0x80, 0x63, 0x80, 0xBF, 0x64))
        );
        // Overlong forms and surrogates are rejected at the first byte that cannot be right.
        assertEquals("��", decode(bytes(0xC0, 0xAF)));
        assertEquals("���", decode(bytes(0xE0, 0x80, 0xAF)));
        assertEquals("����", decode(bytes(0xF0, 0x80, 0x80, 0xAF)));
        assertEquals("���", decode(bytes(0xED, 0xA0, 0x80)));
        assertEquals("����", decode(bytes(0xF4, 0x90, 0x80, 0x80)));
        assertEquals("���", decode(bytes(0xFF, 0xFE, 0x80)));
        // A truncated sequence is one replacement, however long it was.
        assertEquals("�", decode(bytes(0xF0, 0x9F, 0x98)));
        assertEquals("a�", decode(bytes('a', 0xE2, 0x82)));
        assertEquals("�a", decode(bytes(0xE2, 0x82, 'a')));
    }

    @Test
    void matchesTheJdkOnRandomBytes() throws Exception {
        var random = new Random(2);
        for (var round = 0; round < 2000; round++) {
            var input = new byte[random.nextInt(24)];
            for (var i = 0; i < input.length; i++) {
                // Skewed towards the interesting bytes: lead bytes, continuation bytes, ASCII.
                input[i] = (byte) switch (random.nextInt(4)) {
                    case 0 -> random.nextInt(0x80);
                    case 1 -> 0x80 + random.nextInt(0x40);
                    case 2 -> 0xC0 + random.nextInt(0x40);
                    default -> random.nextInt(256);
                };
            }
            // The JDK's decoder also replaces maximal subparts, except that it takes ED followed by a surrogate's
            // continuation byte for one error instead of two (the standard says two), so ED is left out.
            for (var i = 0; i < input.length; i++) if ((input[i] & 0xFF) == 0xED) input[i] = (byte) 0xEC;
            var expected = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)
                .decode(ByteBuffer.wrap(input)).toString();
            // The JDK keeps a leading BOM.
            assertEquals(expected, Utf8Decoder.decode(input, false, true), java.util.HexFormat.of().formatHex(input));
        }
    }

    @Test
    void fatalDecoderThrows() {
        var e = assertThrows(CodecException.class, () -> Utf8Decoder.decode(bytes(0x61, 0xFF), true, false));
        assertEquals("ERR_ENCODING_INVALID_ENCODED_DATA", e.code());
        assertThrows(CodecException.class, () -> Utf8Decoder.decode(bytes(0xE2, 0x82), true, false));
        assertThrows(CodecException.class, () -> Utf8Decoder.decode(bytes(0xC0, 0x80), true, false));
        assertEquals("€", assertDoesNotThrow(() -> Utf8Decoder.decode(bytes(0xE2, 0x82, 0xAC), true, false)));
    }

    @Test
    void dropsTheByteOrderMarkUnlessIgnored() throws CodecException {
        var withBom = bytes(0xEF, 0xBB, 0xBF, 'A');
        assertEquals("A", Utf8Decoder.decode(withBom, false, false));
        assertEquals("﻿A", Utf8Decoder.decode(withBom, false, true));
        // Only one, and only at the start.
        assertEquals("﻿A", Utf8Decoder.decode(bytes(0xEF, 0xBB, 0xBF, 0xEF, 0xBB, 0xBF, 'A'), false, false));
        assertEquals("A﻿", Utf8Decoder.decode(bytes('A', 0xEF, 0xBB, 0xBF), false, false));
        assertEquals("", Utf8Decoder.decode(bytes(0xEF, 0xBB, 0xBF), false, false));
    }

    @Test
    void streamingKeepsIncompleteSequences() throws CodecException {
        var text = "aé€😀z";
        var data = text.getBytes(StandardCharsets.UTF_8);

        // Split into two chunks at every position, and into single bytes.
        for (var split = 0; split <= data.length; split++) {
            var decoder = new Utf8Decoder(true, false);
            var out = decoder.decode(data, 0, split, true) + decoder.decode(data, split, data.length - split, false);
            assertEquals(text, out, "split at " + split);
        }

        var decoder = new Utf8Decoder(true, false);
        var out = new StringBuilder();
        for (var b : data) out.append(decoder.decode(new byte[]{ b }, 0, 1, true));
        assertTrue(!decoder.isPending());
        out.append(decoder.decode(new byte[0], 0, 0, false));
        assertEquals(text, out.toString());
    }

    @Test
    void streamingFlushReportsTheIncompleteTail() throws CodecException {
        var decoder = new Utf8Decoder(false, false);
        assertEquals("a", decoder.decode(bytes('a', 0xE2, 0x82), 0, 3, true));
        assertTrue(decoder.isPending());
        assertEquals("�", decoder.decode(new byte[0], 0, 0, false));
        assertFalse(decoder.isPending());

        var fatal = new Utf8Decoder(true, false);
        fatal.decode(bytes(0xE2), 0, 1, true);
        assertThrows(CodecException.class, () -> fatal.decode(new byte[0], 0, 0, false));
        // The decoder starts afresh after an error.
        assertEquals("a", fatal.decode(bytes('a'), 0, 1, false));
    }

    @Test
    void aNewSequenceInterruptsAPendingOneAcrossChunks() throws CodecException {
        var decoder = new Utf8Decoder(false, false);
        assertEquals("", decoder.decode(bytes(0xE2, 0x82), 0, 2, true));
        assertEquals("�A", decoder.decode(bytes('A'), 0, 1, true));
    }

    @Test
    void streamingByteOrderMarkSplitAcrossChunks() throws CodecException {
        var decoder = new Utf8Decoder(false, false);
        var out = decoder.decode(bytes(0xEF, 0xBB), 0, 2, true) + decoder.decode(bytes(0xBF, 'x'), 0, 2, true);
        assertEquals("x", out);
        // The mark is only dropped at the start of a stream, and a flush starts a new one.
        assertEquals("﻿", decoder.decode(bytes(0xEF, 0xBB, 0xBF), 0, 3, true));
        decoder.decode(new byte[0], 0, 0, false);
        assertEquals("y", decoder.decode(bytes(0xEF, 0xBB, 0xBF, 'y'), 0, 4, false));
    }

    @Test
    void roundTrips() throws CodecException {
        var text = "Hello, wörld € 😀 \u0000 end";
        assertEquals(text, decode(Utf8.encode(text)));
        // A lone surrogate does not survive: it was replaced when encoding.
        assertEquals("a�b", decode(Utf8.encode("a\uD800b")));
    }

    private static byte[] concat(byte[] a, byte[] b) {
        var out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
