// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.audio;

import dev.averagewebdev.ccpolyglot.core.codec.Dfpwm;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;

/**
 * Audio data as a stream of speaker-ready chunks (20.L L6i, shared by JavaScript's {@code Audio} and Lua's
 * {@code audio.newSource}): a track knows its length, can seek and hands out the next chunk of signed 8-bit, 48 kHz,
 * mono samples. Two formats are read, the ones the speaker plays without conversion: DFPWM (headerless) and PCM WAV
 * (8-bit unsigned or 16-bit signed, mono, 48 kHz). Everything else is rejected by its magic bytes with a message that
 * says what to convert to.
 */
public abstract sealed class AudioTrack {
    /** Samples per second of the speaker's audio. */
    public static final int SAMPLE_RATE = 48000;
    /** Samples per chunk handed to the speaker (it takes at most 128 × 1024 in one call). */
    public static final int CHUNK_SAMPLES = 64 * 1024;

    private static final String CONVERT_HINT = "convert it to DFPWM or to mono 48 kHz PCM WAV "
        + "(ffmpeg -i in -ac 1 -ar 48000 -c:a pcm_u8 out.wav)";
    private static final byte[] EMPTY = new byte[0];

    /** Data that is no supported format, with the reason. */
    public static final class UnsupportedFormatException extends Exception {
        private static final long serialVersionUID = 1L;

        UnsupportedFormatException(String message) {
            super(message);
        }
    }

    private AudioTrack() {
    }

    /** {@code "dfpwm"} or {@code "wav"}. */
    public abstract String format();

    /** The length in seconds. */
    public abstract double duration();

    /** Where the next chunk starts, in seconds. */
    public abstract double position();

    /** Continue from {@code seconds}, clamped to the track. */
    public abstract void seek(double seconds);

    /** The next chunk of samples (two's complement bytes), empty at the end. */
    public abstract byte[] next();

    /**
     * The track of {@code bytes}: PCM WAV by its header, DFPWM unless the bytes look like another known format.
     *
     * @param bytes The audio data; the track keeps it.
     * @return The track.
     * @throws UnsupportedFormatException For data that is empty, another format or an unsupported WAV.
     */
    public static AudioTrack of(byte[] bytes) throws UnsupportedFormatException {
        if (bytes.length == 0) throw new UnsupportedFormatException("The audio data is empty");
        if (ascii(bytes, 0, 4).equals("RIFF") && ascii(bytes, 8, 4).equals("WAVE")) return wav(bytes);
        var foreign = foreignFormat(bytes);
        if (foreign != null) throw new UnsupportedFormatException(foreign + " audio is not supported: " + CONVERT_HINT);
        return new DfpwmTrack(bytes);
    }

    private static String ascii(byte[] bytes, int at, int length) {
        if (at >= bytes.length) return "";
        return new String(bytes, at, Math.min(length, bytes.length - at), StandardCharsets.ISO_8859_1);
    }

    private static int u8(byte[] bytes, int at) {
        return bytes[at] & 0xff;
    }

    private static int u16(byte[] bytes, int at) {
        return u8(bytes, at) | u8(bytes, at + 1) << 8;
    }

    private static long u32(byte[] bytes, int at) {
        return (u16(bytes, at) | (long) u16(bytes, at + 2) << 16) & 0xffffffffL;
    }

    /** The name of a well-known format that is not supported, from its magic bytes; null for anything else. */
    static @Nullable String foreignFormat(byte[] bytes) {
        var head = ascii(bytes, 0, 4);
        if (head.equals("OggS")) return "Ogg";
        if (head.equals("fLaC")) return "FLAC";
        if (head.equals("RIFF") && !ascii(bytes, 8, 4).equals("WAVE")) return "RIFF";
        if (ascii(bytes, 4, 4).equals("ftyp")) return "MP4";
        if (head.startsWith("ID3")) return "MP3";
        // A valid MPEG audio frame header: 11 sync bits, a defined version, layer and bitrate.
        if (bytes.length >= 4 && u8(bytes, 0) == 0xff && (u8(bytes, 1) & 0xe0) == 0xe0 && (u8(bytes, 1) & 0x18) != 0x08
            && (u8(bytes, 1) & 0x06) != 0 && (u8(bytes, 2) & 0xf0) != 0xf0 && (u8(bytes, 2) & 0x0c) != 0x0c) {
            return "MP3";
        }
        return null;
    }

    private static AudioTrack wav(byte[] bytes) throws UnsupportedFormatException {
        int format = -1, channels = 0, bits = 0;
        long rate = 0;
        var at = 12L;
        while (at + 8 <= bytes.length) {
            var id = ascii(bytes, (int) at, 4);
            var size = u32(bytes, (int) at + 4);
            var body = (int) at + 8;
            if (id.equals("fmt ") && size >= 16 && body + 16 <= bytes.length) {
                format = u16(bytes, body);
                // WAVE_FORMAT_EXTENSIBLE: the sub-format's first two bytes say PCM.
                if (format == 0xfffe && size >= 26 && body + 26 <= bytes.length) format = u16(bytes, body + 24);
                channels = u16(bytes, body + 2);
                rate = u32(bytes, body + 4);
                bits = u16(bytes, body + 14);
            } else if (id.equals("data")) {
                if (format < 0) throw new UnsupportedFormatException("The WAV file has no format chunk");
                if (format != 1) throw new UnsupportedFormatException("Only PCM WAV is supported; " + CONVERT_HINT);
                if (channels != 1 || rate != SAMPLE_RATE || (bits != 8 && bits != 16)) {
                    throw new UnsupportedFormatException("The speaker plays mono " + SAMPLE_RATE / 1000 + " kHz audio; "
                        + "this WAV has " + channels + " channel(s), " + rate + " Hz and " + bits + " bits: " + CONVERT_HINT);
                }
                // A size that runs past the end (or a streamed file's 0xFFFFFFFF) means "to the end".
                var length = (int) Math.min(size, bytes.length - body);
                if (length < bits / 8) throw new UnsupportedFormatException("The WAV file has no audio data");
                return new WavTrack(bytes, body, length, bits);
            }
            at = body + size + (size & 1);
        }
        throw new UnsupportedFormatException("The WAV file has no audio data");
    }

    /** A DFPWM stream: 8 samples per byte, decoded chunk by chunk. */
    private static final class DfpwmTrack extends AudioTrack {
        private final byte[] bytes;
        private int at;
        private Dfpwm.Decoder decoder = new Dfpwm.Decoder();

        DfpwmTrack(byte[] bytes) {
            this.bytes = bytes;
        }

        @Override
        public String format() {
            return "dfpwm";
        }

        @Override
        public double duration() {
            return bytes.length * 8.0 / SAMPLE_RATE;
        }

        @Override
        public double position() {
            return at * 8.0 / SAMPLE_RATE;
        }

        @Override
        public void seek(double seconds) {
            at = (int) Math.min(bytes.length, Math.max(0, Math.floor(seconds * SAMPLE_RATE / 8)));
            decoder = new Dfpwm.Decoder();
        }

        @Override
        public byte[] next() {
            if (at >= bytes.length) return EMPTY;
            var end = Math.min(bytes.length, at + CHUNK_SAMPLES / 8);
            var chunk = decoder.decode(bytes, at, end - at);
            at = end;
            return chunk;
        }
    }

    /** Mono 48 kHz PCM from a WAV file's data chunk. */
    private static final class WavTrack extends AudioTrack {
        private final byte[] bytes;
        private final int start;
        private final int bytesPerSample;
        private final int count;
        private int at;

        WavTrack(byte[] bytes, int start, int length, int bits) {
            this.bytes = bytes;
            this.start = start;
            bytesPerSample = bits / 8;
            count = length / bytesPerSample;
        }

        @Override
        public String format() {
            return "wav";
        }

        @Override
        public double duration() {
            return (double) count / SAMPLE_RATE;
        }

        @Override
        public double position() {
            return (double) at / SAMPLE_RATE;
        }

        @Override
        public void seek(double seconds) {
            at = (int) Math.min(count, Math.max(0, Math.floor(seconds * SAMPLE_RATE)));
        }

        @Override
        public byte[] next() {
            if (at >= count) return EMPTY;
            var n = Math.min(CHUNK_SAMPLES, count - at);
            var out = new byte[n];
            if (bytesPerSample == 1) {
                var p = start + at;
                for (var i = 0; i < n; i++) out[i] = (byte) (u8(bytes, p + i) - 128);
            } else {
                // 16-bit little-endian: the high byte is the signed 8-bit sample.
                var p = start + at * 2 + 1;
                for (var i = 0; i < n; i++) out[i] = bytes[p + i * 2];
            }
            at += n;
            return out;
        }
    }
}
