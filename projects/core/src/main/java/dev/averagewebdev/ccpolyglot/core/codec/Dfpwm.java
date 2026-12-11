// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.codec;

import java.util.Arrays;

/**
 * DFPWM1a (Dynamic Filter Pulse Width Modulation), bit-compatible with CC: Tweaked's speaker: the encoder is the one of
 * {@code DfpwmState} (the old {@code cc.audio.dfpwm} encoder), the decoder the one of the client's {@code DfpwmStream}
 * (and {@code cc.audio.dfpwm}'s decoder), including its anti-jerk and low-pass filters.
 * <p>
 * PCM samples are signed 8-bit ({@code -128..127}) at 48 kHz, eight to a DFPWM byte, least significant bit first. An
 * {@link Encoder} / {@link Decoder} holds the state of one stream, so a stream can be coded in chunks.
 */
public final class Dfpwm {
    private static final int PREC = 10;
    private static final int STRENGTH_MIN = 2 << PREC - 8;
    private static final int LOW_PASS_STRENGTH = 140;

    private Dfpwm() {
    }

    /** The adaptive predictor both directions share: the "charge" follows the bits with a variable strength. */
    private abstract static class Predictor {
        int charge;
        int strength;
        boolean previousBit;

        /** Advance by one bit; the new charge is left in {@link #charge}. */
        final void update(boolean currentBit) {
            var target = currentBit ? 127 : -128;

            // q' <- q + (s * (t - q) + 128) / 256
            var nextCharge = charge + (strength * (target - charge) + (1 << PREC - 1) >> PREC);
            if (nextCharge == charge && nextCharge != target) nextCharge += currentBit ? 1 : -1;

            var z = currentBit == previousBit ? (1 << PREC) - 1 : 0;
            var nextStrength = strength;
            if (strength != z) nextStrength += currentBit == previousBit ? 1 : -1;
            if (nextStrength < STRENGTH_MIN) nextStrength = STRENGTH_MIN;

            charge = nextCharge;
            strength = nextStrength;
            previousBit = currentBit;
        }
    }

    /** Converts PCM to DFPWM. */
    public static final class Encoder extends Predictor {
        /**
         * Encode samples.
         *
         * @param pcm    The samples, as signed bytes.
         * @param offset The first sample.
         * @param length The number of samples. A final group of fewer than eight is padded with silence (zeros), as the
         *               old Lua encoder did.
         * @return The DFPWM bytes: {@code ceil(length / 8)}.
         */
        public byte[] encode(byte[] pcm, int offset, int length) {
            var out = new byte[(length + 7) / 8];
            var end = offset + length;
            var pos = offset;
            for (var i = 0; i < out.length; i++) {
                var value = 0;
                for (var j = 0; j < 8; j++) {
                    var level = pos < end ? pcm[pos++] : 0;
                    var bit = level > charge || level == charge && charge == 127;
                    value = value >> 1 | (bit ? 0x80 : 0);
                    update(bit);
                }
                out[i] = (byte) value;
            }
            return out;
        }
    }

    /** Converts DFPWM to PCM. */
    public static final class Decoder extends Predictor {
        private int lowPassCharge;

        /**
         * Decode DFPWM.
         *
         * @return The samples, as signed bytes: eight for every input byte.
         */
        public byte[] decode(byte[] dfpwm, int offset, int length) {
            var out = new byte[length * 8];
            var n = 0;
            for (var i = 0; i < length; i++) {
                var value = dfpwm[offset + i];
                for (var j = 0; j < 8; j++) {
                    var bit = (value & 1) != 0;
                    var previousCharge = charge;
                    var previous = previousBit;
                    update(bit);

                    // Anti-jerk, then the low-pass filter: out <- out + ((x - out) * 140 + 128) / 256.
                    var filtered = bit == previous ? charge : charge + previousCharge + 1 >> 1;
                    lowPassCharge += ((filtered - lowPassCharge) * LOW_PASS_STRENGTH + 0x80) >> 8;

                    out[n++] = (byte) lowPassCharge;
                    value >>= 1;
                }
            }
            return n == out.length ? out : Arrays.copyOf(out, n);
        }
    }
}
