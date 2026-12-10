// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static dev.averagewebdev.ccpolyglot.core.codec.DfpwmVectors.bytes;
import static org.junit.jupiter.api.Assertions.*;

class DfpwmTest {
    @Test
    void encodesTheSpeakerTestVector() {
        var input = bytes(DfpwmVectors.ENCODE_INPUT);
        var expected = bytes(DfpwmVectors.ENCODE_OUTPUT);
        assertArrayEquals(expected, new Dfpwm.Encoder().encode(input, 0, input.length));
    }

    @Test
    void decodesTheSpeakerTestVector() {
        var input = bytes(DfpwmVectors.DECODE_INPUT);
        var expected = bytes(DfpwmVectors.DECODE_OUTPUT);
        assertArrayEquals(expected, new Dfpwm.Decoder().decode(input, 0, input.length));
    }

    /** {@code DfpwmState.pushBuffer}'s inner loop, as the speaker runs it. */
    private static byte[] referenceEncode(byte[] samples) {
        var charge = 0;
        var strength = 0;
        var previousBit = false;
        var out = new byte[samples.length / 8];
        for (var i = 0; i < out.length; i++) {
            var thisByte = 0;
            for (var j = 0; j < 8; j++) {
                int level = samples[i * 8 + j];
                var currentBit = level > charge || (level == charge && charge == 127);
                var target = currentBit ? 127 : -128;
                var nextCharge = charge + ((strength * (target - charge) + (1 << 9)) >> 10);
                if (nextCharge == charge && nextCharge != target) nextCharge += currentBit ? 1 : -1;
                var z = currentBit == previousBit ? (1 << 10) - 1 : 0;
                var nextStrength = strength;
                if (strength != z) nextStrength += currentBit == previousBit ? 1 : -1;
                if (nextStrength < 2 << 2) nextStrength = 2 << 2;
                charge = nextCharge;
                strength = nextStrength;
                previousBit = currentBit;
                thisByte = (thisByte >> 1) + (currentBit ? 128 : 0);
            }
            out[i] = (byte) thisByte;
        }
        return out;
    }

    /** {@code DfpwmStream.push}'s inner loop, as the client plays it (with the same signed result). */
    private static byte[] referenceDecode(byte[] data) {
        var charge = 0;
        var strength = 0;
        var previousBit = false;
        var lowPassCharge = 0;
        var out = new byte[data.length * 8];
        var n = 0;
        for (var inputByte : data) {
            for (var j = 0; j < 8; j++) {
                var currentBit = (inputByte & 1) != 0;
                var target = currentBit ? 127 : -128;
                var nextCharge = charge + ((strength * (target - charge) + (1 << 9)) >> 10);
                if (nextCharge == charge && nextCharge != target) nextCharge += currentBit ? 1 : -1;
                var z = currentBit == previousBit ? (1 << 10) - 1 : 0;
                var nextStrength = strength;
                if (strength != z) nextStrength += currentBit == previousBit ? 1 : -1;
                if (nextStrength < 2 << 2) nextStrength = 2 << 2;
                var chargeWithAntijerk = currentBit == previousBit ? nextCharge : nextCharge + charge + 1 >> 1;
                lowPassCharge += ((chargeWithAntijerk - lowPassCharge) * 140 + 0x80) >> 8;
                charge = nextCharge;
                strength = nextStrength;
                previousBit = currentBit;
                out[n++] = (byte) lowPassCharge;
                inputByte >>= 1;
            }
        }
        return out;
    }

    private static byte[] noise(Random random, int length) {
        var samples = new byte[length];
        random.nextBytes(samples);
        return samples;
    }

    private static byte[] sine(int length, double frequency, double amplitude) {
        var samples = new byte[length];
        for (var i = 0; i < length; i++) {
            samples[i] = (byte) Math.round(amplitude * Math.sin(2 * Math.PI * frequency * i / 48000));
        }
        return samples;
    }

    @Test
    void matchesTheSpeakerOnRandomData() {
        var random = new Random(4);
        for (var round = 0; round < 50; round++) {
            var samples = noise(random, 8 * (1 + random.nextInt(300)));
            var encoded = new Dfpwm.Encoder().encode(samples, 0, samples.length);
            assertArrayEquals(referenceEncode(samples), encoded);
            assertArrayEquals(referenceDecode(encoded), new Dfpwm.Decoder().decode(encoded, 0, encoded.length));

            // Arbitrary bytes are valid DFPWM as well.
            var data = noise(random, 1 + random.nextInt(300));
            assertArrayEquals(referenceDecode(data), new Dfpwm.Decoder().decode(data, 0, data.length));
        }
    }

    @Test
    void matchesTheSpeakerAtTheExtremes() {
        for (var level : new int[]{ -128, 127, 0 }) {
            var samples = new byte[8 * 400];
            Arrays.fill(samples, (byte) level);
            var encoded = new Dfpwm.Encoder().encode(samples, 0, samples.length);
            assertArrayEquals(referenceEncode(samples), encoded);
            assertArrayEquals(referenceDecode(encoded), new Dfpwm.Decoder().decode(encoded, 0, encoded.length));
        }
        var alternating = new byte[8 * 400];
        for (var i = 0; i < alternating.length; i++) alternating[i] = (byte) (i % 2 == 0 ? 127 : -128);
        var encoded = new Dfpwm.Encoder().encode(alternating, 0, alternating.length);
        assertArrayEquals(referenceEncode(alternating), encoded);
    }

    @Test
    void chunkedCodingEqualsOneShot() {
        var random = new Random(5);
        var samples = sine(8 * 3000, 440, 90);
        for (var i = 0; i < samples.length; i += 17) samples[i] = (byte) random.nextInt(256);

        var encoded = new Dfpwm.Encoder().encode(samples, 0, samples.length);

        // Encode in chunks of different (multiple-of-eight) sizes with one encoder.
        var encoder = new Dfpwm.Encoder();
        var chunked = new java.io.ByteArrayOutputStream();
        var pos = 0;
        while (pos < samples.length) {
            var n = Math.min(samples.length - pos, 8 * (1 + random.nextInt(100)));
            chunked.writeBytes(encoder.encode(samples, pos, n));
            pos += n;
        }
        assertArrayEquals(encoded, chunked.toByteArray());

        // And decode in chunks of any size: no alignment needed, the state is per bit.
        var decoded = new Dfpwm.Decoder().decode(encoded, 0, encoded.length);
        var decoder = new Dfpwm.Decoder();
        var decodedChunked = new java.io.ByteArrayOutputStream();
        pos = 0;
        while (pos < encoded.length) {
            var n = Math.min(encoded.length - pos, 1 + random.nextInt(200));
            decodedChunked.writeBytes(decoder.decode(encoded, pos, n));
            pos += n;
        }
        assertArrayEquals(decoded, decodedChunked.toByteArray());
    }

    @Test
    void padsAFinalPartialGroupWithSilence() {
        var samples = new byte[]{ 10, 20, 30 };
        var padded = new byte[]{ 10, 20, 30, 0, 0, 0, 0, 0 };
        assertArrayEquals(new Dfpwm.Encoder().encode(padded, 0, 8), new Dfpwm.Encoder().encode(samples, 0, 3));
        assertEquals(2, new Dfpwm.Encoder().encode(new byte[9], 0, 9).length);
        assertEquals(0, new Dfpwm.Encoder().encode(new byte[0], 0, 0).length);
        assertEquals(0, new Dfpwm.Decoder().decode(new byte[0], 0, 0).length);
    }

    @Test
    void respectsOffsetAndLength() {
        var samples = sine(64, 1000, 50);
        var framed = new byte[80];
        System.arraycopy(samples, 0, framed, 8, 64);
        assertArrayEquals(
            new Dfpwm.Encoder().encode(samples, 0, 64),
            new Dfpwm.Encoder().encode(framed, 8, 64)
        );
    }

    @Test
    void roundTripStaysCloseToTheInput() {
        // DFPWM is lossy; a slow sine wave must come back close to itself (after the filters settle).
        for (var amplitude : new double[]{ 40, 100 }) {
            var samples = sine(48000, 220, amplitude);
            var encoded = new Dfpwm.Encoder().encode(samples, 0, samples.length);
            assertEquals(6000, encoded.length);
            var decoded = new Dfpwm.Decoder().decode(encoded, 0, encoded.length);
            assertEquals(samples.length, decoded.length);

            var sum = 0.0;
            var count = 0;
            for (var i = 4800; i < samples.length; i++) {
                var error = samples[i] - decoded[i];
                sum += error * error;
                count++;
            }
            var rms = Math.sqrt(sum / count);
            assertTrue(rms < amplitude * 0.2, "rms error " + rms + " for amplitude " + amplitude);
        }
    }

    @Test
    void silenceDecodesToNearSilence() {
        var encoded = new Dfpwm.Encoder().encode(new byte[8 * 1000], 0, 8000);
        var decoded = new Dfpwm.Decoder().decode(encoded, 0, encoded.length);
        for (var i = 1000; i < decoded.length; i++) assertTrue(Math.abs(decoded[i]) <= 2, "sample " + i + " = " + decoded[i]);
    }
}
