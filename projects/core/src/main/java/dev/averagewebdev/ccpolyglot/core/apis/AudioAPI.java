// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.audio.AudioTrack;

import java.nio.ByteBuffer;
import java.util.Map;

/**
 * The engine-internal {@code internal/audio} module (20.L L6i): audio data read into speaker-ready chunks
 * ({@link AudioTrack}) for JavaScript's {@code Audio} and Lua's {@code audio.newSource}, so both accept and reject the
 * same data. Playing (feeding the speakers, waiting for room) stays in each language. Its types are hand-written
 * ({@code types/internal_audio.d.ts}): the class carries no {@code @cc.module} tag.
 */
public class AudioAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/audio" };
    }

    /**
     * Read audio data: PCM WAV (mono, 48 kHz, 8 or 16 bits) or DFPWM.
     *
     * @param data The audio data.
     * @return The track.
     * @throws ScriptException With the code {@code ERR_AUDIO_FORMAT} for empty data, another format or an unsupported
     *                         WAV.
     */
    @ScriptFunction
    public final Track openTrack(ByteBuffer data) throws ScriptException {
        var bytes = new byte[data.remaining()];
        data.duplicate().get(bytes);
        try {
            return new Track(AudioTrack.of(bytes));
        } catch (AudioTrack.UnsupportedFormatException e) {
            throw new ScriptException(String.valueOf(e.getMessage()), Map.of("code", "ERR_AUDIO_FORMAT"));
        }
    }

    /** A track: its length, where it is, and its next chunk. */
    public static final class Track {
        private final AudioTrack track;

        Track(AudioTrack track) {
            this.track = track;
        }

        /**
         * The format.
         *
         * @return {@code "dfpwm"} or {@code "wav"}.
         */
        @ScriptFunction
        public String getFormat() {
            return track.format();
        }

        /**
         * The length.
         *
         * @return Seconds.
         */
        @ScriptFunction
        public double getDuration() {
            return track.duration();
        }

        /**
         * Where the next chunk starts.
         *
         * @return Seconds.
         */
        @ScriptFunction
        public double getPosition() {
            return track.position();
        }

        /**
         * Continue from a position, clamped to the track.
         *
         * @param seconds The position in seconds.
         */
        @ScriptFunction
        public void seek(double seconds) {
            track.seek(seconds);
        }

        /**
         * The next chunk of at most 65536 samples.
         *
         * @return Signed 8-bit samples as two's complement bytes; empty at the end.
         */
        @ScriptFunction
        public byte[] next() {
            return track.next();
        }
    }
}
