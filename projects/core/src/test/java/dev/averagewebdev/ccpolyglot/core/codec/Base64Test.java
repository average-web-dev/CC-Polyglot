// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import dev.averagewebdev.ccpolyglot.core.codec.Base64.LastChunk;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class Base64Test {
    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static String encode(byte[] bytes) {
        return Base64.encode(bytes, 0, bytes.length, false, true);
    }

    private static byte[] decode(String text, LastChunk lastChunk) throws CodecException {
        return Base64.decode(text, false, lastChunk, Integer.MAX_VALUE).bytes();
    }

    @Test
    void encodesTheRfc4648Vectors() {
        assertEquals("", encode(ascii("")));
        assertEquals("Zg==", encode(ascii("f")));
        assertEquals("Zm8=", encode(ascii("fo")));
        assertEquals("Zm9v", encode(ascii("foo")));
        assertEquals("Zm9vYg==", encode(ascii("foob")));
        assertEquals("Zm9vYmE=", encode(ascii("fooba")));
        assertEquals("Zm9vYmFy", encode(ascii("foobar")));
    }

    @Test
    void encodesWithoutPaddingAndWithTheUrlAlphabet() {
        var bytes = new byte[]{ (byte) 0xFB, (byte) 0xFF, (byte) 0xBF, (byte) 0xFB, (byte) 0xFF };
        assertEquals("+/+/+/8=", Base64.encode(bytes, 0, 5, false, true));
        assertEquals("-_-_-_8=", Base64.encode(bytes, 0, 5, true, true));
        assertEquals("-_-_-_8", Base64.encode(bytes, 0, 5, true, false));
        assertEquals("Zg", Base64.encode(ascii("f"), 0, 1, false, false));
        assertEquals("Zm8", Base64.encode(ascii("fo"), 0, 2, false, false));
        assertEquals("Zm9v", Base64.encode(ascii("foo"), 0, 3, false, false));
        assertEquals("b2I=", Base64.encode(ascii("foob"), 2, 2, false, true));
    }

    @Test
    void roundTripsRandomData() throws CodecException {
        var random = new Random(3);
        for (var length = 0; length < 70; length++) {
            var data = new byte[length];
            random.nextBytes(data);
            for (var url : new boolean[]{ false, true }) {
                for (var padding : new boolean[]{ false, true }) {
                    var text = Base64.encode(data, 0, length, url, padding);
                    assertArrayEquals(data, Base64.decode(text, url, LastChunk.LOOSE, Integer.MAX_VALUE).bytes(), text);
                    if (padding) {
                        assertArrayEquals(data, Base64.decode(text, url, LastChunk.STRICT, Integer.MAX_VALUE).bytes(), text);
                    }
                    if (!url) assertArrayEquals(data, Base64.decodeForgiving(text), text);
                }
            }
            assertEquals(java.util.Base64.getEncoder().encodeToString(data), encode(data));
        }
    }

    // ── forgiving-base64 decode (atob) ──────────────────────────────────────

    @Test
    void forgivingDecodesTheWhatwgVectors() throws CodecException {
        assertArrayEquals(new byte[0], Base64.decodeForgiving(""));
        assertArrayEquals(new byte[0], Base64.decodeForgiving(" \t\n\f\r "));
        assertArrayEquals(ascii("foobar"), Base64.decodeForgiving("Zm9vYmFy"));
        assertArrayEquals(ascii("foob"), Base64.decodeForgiving("Zm9vYg=="));
        assertArrayEquals(ascii("foob"), Base64.decodeForgiving("Zm9vYg"));
        assertArrayEquals(ascii("fooba"), Base64.decodeForgiving("Zm9vYmE="));
        assertArrayEquals(ascii("fooba"), Base64.decodeForgiving("Zm9vYmE"));
        assertArrayEquals(ascii("foobar"), Base64.decodeForgiving(" Z m9v\nYmFy\t"));
        assertArrayEquals(new byte[]{ 0x69 }, Base64.decodeForgiving("ab=="));
        // Leftover bits are ignored.
        assertArrayEquals(new byte[]{ 0x69 }, Base64.decodeForgiving("ab"));
        assertArrayEquals(new byte[]{ (byte) 0xFB, (byte) 0xFF }, Base64.decodeForgiving("+/8="));
    }

    @Test
    void forgivingRejectsWhatTheStandardRejects() {
        for (var bad : new String[]{ "a", "abcde", "=", "====", "ab=", "ab=c", "ab===", "a===", "Zm9v=", "Zm9v===", "-_8=", "Zm9vé", "Zm 9 v", "ab==cd" }) {
            var e = assertThrows(CodecException.class, () -> Base64.decodeForgiving(bad), bad);
            assertEquals("ERR_INVALID_BASE64", e.code());
        }
    }

    // ── Uint8Array.fromBase64 ───────────────────────────────────────────────

    @Test
    void looseAcceptsMissingPaddingAndExtraBits() throws CodecException {
        assertArrayEquals(ascii("f"), decode("Zg", LastChunk.LOOSE));
        assertArrayEquals(ascii("f"), decode("Zg==", LastChunk.LOOSE));
        assertArrayEquals(ascii("fo"), decode("Zm8", LastChunk.LOOSE));
        assertArrayEquals(ascii("fo"), decode("Zm8=", LastChunk.LOOSE));
        // "Zh" has non-zero bits left over: loose ignores them.
        assertArrayEquals(ascii("f"), decode("Zh==", LastChunk.LOOSE));
        assertArrayEquals(ascii("foobar"), decode(" Zm9v\n Ym Fy ", LastChunk.LOOSE));
        assertArrayEquals(ascii("f"), decode("Z g = =", LastChunk.LOOSE));
        assertArrayEquals(new byte[0], decode("", LastChunk.LOOSE));
        assertArrayEquals(new byte[0], decode(" \n", LastChunk.LOOSE));
    }

    @Test
    void looseRejectsWhatIsNotRepairable() {
        for (var bad : new String[]{ "Z", "Zm9vZ", "Zg=", "=", "Zm9v=", "Zg==Zg", "Zg===", "Zm=8", "Zg== ", "Zé", "Zm9v-", "Zm9v_" }) {
            assertThrows(CodecException.class, () -> decode(bad, LastChunk.LOOSE), bad);
        }
    }

    @Test
    void strictRequiresPaddingAndZeroBits() throws CodecException {
        assertArrayEquals(ascii("f"), decode("Zg==", LastChunk.STRICT));
        assertArrayEquals(ascii("fo"), decode("Zm8=", LastChunk.STRICT));
        assertArrayEquals(ascii("foobar"), decode("Zm9vYmFy", LastChunk.STRICT));
        for (var bad : new String[]{ "Zg", "Zm8", "Zh==", "Zm9=", "Zg=", "Z" }) {
            assertThrows(CodecException.class, () -> decode(bad, LastChunk.STRICT), bad);
        }
    }

    @Test
    void stopBeforePartialStopsAtTheLastCompleteChunk() throws CodecException {
        var result = Base64.decode("Zm9vYg", false, LastChunk.STOP_BEFORE_PARTIAL, Integer.MAX_VALUE);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9vYg==", false, LastChunk.STOP_BEFORE_PARTIAL, Integer.MAX_VALUE);
        assertArrayEquals(ascii("foob"), result.bytes());
        assertEquals(8, result.read());

        result = Base64.decode("Zm9vYg=", false, LastChunk.STOP_BEFORE_PARTIAL, Integer.MAX_VALUE);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9v Zm9", false, LastChunk.STOP_BEFORE_PARTIAL, Integer.MAX_VALUE);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9vYmFy", false, LastChunk.STOP_BEFORE_PARTIAL, Integer.MAX_VALUE);
        assertArrayEquals(ascii("foobar"), result.bytes());
        assertEquals(8, result.read());

        assertThrows(CodecException.class, () -> decode("Zm9v!", LastChunk.STOP_BEFORE_PARTIAL));
    }

    @Test
    void alphabetsAreExclusive() throws CodecException {
        var standard = new byte[]{ (byte) 0xFB, (byte) 0xFF };
        assertArrayEquals(standard, Base64.decode("+/8=", false, LastChunk.STRICT, Integer.MAX_VALUE).bytes());
        assertArrayEquals(standard, Base64.decode("-_8=", true, LastChunk.STRICT, Integer.MAX_VALUE).bytes());
        assertArrayEquals(standard, Base64.decode("-_8", true, LastChunk.LOOSE, Integer.MAX_VALUE).bytes());
        assertThrows(CodecException.class, () -> Base64.decode("+/8=", true, LastChunk.LOOSE, Integer.MAX_VALUE));
        assertThrows(CodecException.class, () -> Base64.decode("-_8=", false, LastChunk.LOOSE, Integer.MAX_VALUE));
    }

    @Test
    void maxLengthStopsAtAChunkThatFits() throws CodecException {
        var result = Base64.decode("Zm9vYmFy", false, LastChunk.LOOSE, 4);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9vYmFy", false, LastChunk.LOOSE, 3);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9vYmFy", false, LastChunk.LOOSE, 6);
        assertArrayEquals(ascii("foobar"), result.bytes());
        assertEquals(8, result.read());

        result = Base64.decode("Zm9vYmFy", false, LastChunk.LOOSE, 5);
        assertArrayEquals(ascii("foo"), result.bytes());
        assertEquals(4, result.read());

        result = Base64.decode("Zm9vYg==", false, LastChunk.LOOSE, 4);
        assertArrayEquals(ascii("foob"), result.bytes());
        assertEquals(8, result.read());

        result = Base64.decode("Zm9vYg==", false, LastChunk.LOOSE, 0);
        assertArrayEquals(new byte[0], result.bytes());
        assertEquals(0, result.read());

        result = Base64.decode("Zm9vYmFy", false, LastChunk.LOOSE, 1);
        assertArrayEquals(new byte[0], result.bytes());
        assertEquals(0, result.read());
    }
}
