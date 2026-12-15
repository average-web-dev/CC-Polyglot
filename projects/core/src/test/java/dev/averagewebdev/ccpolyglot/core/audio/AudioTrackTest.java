// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.audio;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** {@link AudioTrack}; the players over it are tested by the stdio tests {@code audio.ts} and {@code audio.lua}. */
class AudioTrackTest {
    private static byte[] wav(int channels, int rate, int bits, byte[] samples) {
        var buffer = ByteBuffer.allocate(44 + samples.length).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + samples.length)
            .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16)
            .putShort((short) 1).putShort((short) channels).putInt(rate).putInt(rate * channels * bits / 8)
            .putShort((short) (channels * bits / 8)).putShort((short) bits)
            .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(samples.length).put(samples);
        return buffer.array();
    }

    @Test
    void readsDfpwmInChunks() throws AudioTrack.UnsupportedFormatException {
        var track = AudioTrack.of(new byte[AudioTrack.CHUNK_SAMPLES / 8 + 100]);
        assertEquals("dfpwm", track.format());
        assertEquals((AudioTrack.CHUNK_SAMPLES + 800) / 48000.0, track.duration());
        assertEquals(AudioTrack.CHUNK_SAMPLES, track.next().length);
        assertEquals(800, track.next().length);
        assertEquals(0, track.next().length, "empty at the end");
        track.seek(0);
        assertEquals(0, track.position());
    }

    @Test
    void readsWav() throws AudioTrack.UnsupportedFormatException {
        var eight = AudioTrack.of(wav(1, 48000, 8, new byte[]{ (byte) 0x80, (byte) 0xff, 0 }));
        assertEquals("wav", eight.format());
        assertArrayEquals(new byte[]{ 0, 127, -128 }, eight.next(), "unsigned 8-bit samples made signed");
        var sixteen = AudioTrack.of(wav(1, 48000, 16, new byte[]{ 0x34, 0x12, (byte) 0xff, (byte) 0xff }));
        assertArrayEquals(new byte[]{ 0x12, -1 }, sixteen.next(), "the high byte of 16-bit samples");
    }

    @Test
    void rejectsWhatTheSpeakerCannotPlay() {
        assertEquals("The audio data is empty",
            assertThrows(AudioTrack.UnsupportedFormatException.class, () -> AudioTrack.of(new byte[0])).getMessage());
        assertTrue(assertThrows(AudioTrack.UnsupportedFormatException.class,
            () -> AudioTrack.of("OggS....".getBytes(StandardCharsets.US_ASCII))).getMessage().startsWith("Ogg audio"));
        assertTrue(assertThrows(AudioTrack.UnsupportedFormatException.class,
            () -> AudioTrack.of(wav(2, 44100, 16, new byte[4]))).getMessage()
            .contains("this WAV has 2 channel(s), 44100 Hz and 16 bits"));
        assertEquals("The WAV file has no audio data", assertThrows(AudioTrack.UnsupportedFormatException.class,
            () -> AudioTrack.of(wav(1, 48000, 8, new byte[0]))).getMessage());
    }
}
