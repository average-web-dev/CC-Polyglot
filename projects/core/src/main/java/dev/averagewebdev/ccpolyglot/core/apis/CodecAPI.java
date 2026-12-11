// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.codec.Base64;
import dev.averagewebdev.ccpolyglot.core.codec.CodecException;
import dev.averagewebdev.ccpolyglot.core.codec.Dfpwm;
import dev.averagewebdev.ccpolyglot.core.codec.Hex;
import dev.averagewebdev.ccpolyglot.core.codec.SingleByte;
import dev.averagewebdev.ccpolyglot.core.codec.Utf8;
import dev.averagewebdev.ccpolyglot.core.codec.Utf8Decoder;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;

/**
 * The engine-internal {@code internal/codec} module: byte ↔ text and audio codecs for the hot paths that interpreted
 * code is too slow for. The standard APIs ({@code TextEncoder}, {@code atob}, {@code Uint8Array.fromBase64},
 * {@code Audio}, …) wrap it.
 * <p>
 * Every function is plain computation: none blocks, so all of them work inside async code. Byte arguments are
 * {@code Uint8Array}s (or anything the engine accepts as binary data); byte results are returned the same way.
 * <p>
 * The types are hand-written in {@code types/codec.d.ts}, not generated.
 */
public class CodecAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/codec" };
    }

    /**
     * @param fatal     Throw on invalid data instead of inserting U+FFFD.
     * @param ignoreBOM Keep a leading byte order mark instead of dropping it.
     */
    public record Utf8DecodeOptions(@Nullable Boolean fatal, @Nullable Boolean ignoreBOM) {
    }

    /**
     * @param alphabet    {@code "base64"} (default) or {@code "base64url"}.
     * @param omitPadding Leave out the trailing {@code =}.
     */
    public record Base64EncodeOptions(@Nullable String alphabet, @Nullable Boolean omitPadding) {
    }

    /**
     * @param alphabet          {@code "base64"} (default) or {@code "base64url"}.
     * @param lastChunkHandling {@code "loose"} (default), {@code "strict"} or {@code "stop-before-partial"}.
     * @param maxLength         The most bytes to decode.
     */
    public record Base64DecodeOptions(@Nullable String alphabet, @Nullable String lastChunkHandling, @Nullable Integer maxLength) {
    }

    /**
     * The result of {@link #base64DecodePartial}.
     *
     * @param bytes The decoded bytes.
     * @param read  How many characters of the text were consumed.
     */
    public record Base64Decoded(byte[] bytes, int read) {
    }

    // ── UTF-8 ───────────────────────────────────────────────────────────────

    /**
     * Encode a string as UTF-8. A lone surrogate becomes U+FFFD, as {@code TextEncoder} does.
     *
     * @param text The string.
     * @return The bytes.
     * @throws ScriptException If the result would be larger than the engine's {@code ArrayBuffer} limit.
     */
    @ScriptFunction
    public final byte[] utf8Encode(String text) throws ScriptException {
        var length = Utf8.encodedLength(text);
        checkBytes(length);
        return Utf8.encode(text, length);
    }

    /**
     * Decode UTF-8 as {@code new TextDecoder("utf-8", options).decode(bytes)} does.
     *
     * @param bytes   The bytes.
     * @param options The decoder options.
     * @return The string.
     * @throws ScriptException If {@code fatal} is set and the bytes are not valid UTF-8, or if the text would be longer
     *                         than the engine's string limit.
     * @cc-r.options
     */
    @ScriptFunction
    public final String utf8Decode(ByteBuffer bytes, Optional<Utf8DecodeOptions> options) throws ScriptException {
        var array = toArray(bytes);
        try {
            // The text is never longer than the bytes, which the ArrayBuffer limit bounds, so check the exact length
            // afterwards instead of rejecting valid multi-byte text up front.
            return checkString(Utf8Decoder.decode(array, fatal(options), ignoreBom(options)));
        } catch (CodecException e) {
            throw error(e);
        }
    }

    /**
     * Create a streaming UTF-8 decoder: {@code TextDecoder}'s {@code stream: true} mode, where an incomplete sequence at
     * the end of one chunk is completed by the next.
     *
     * @param options The decoder options.
     * @return The decoder.
     * @cc-r.options
     */
    @ScriptFunction
    public final Utf8StreamDecoder createUtf8Decoder(Optional<Utf8DecodeOptions> options) {
        return new Utf8StreamDecoder(new Utf8Decoder(fatal(options), ignoreBom(options)));
    }

    /** A UTF-8 decoder that keeps its state between calls. */
    public static final class Utf8StreamDecoder {
        private final Utf8Decoder decoder;

        Utf8StreamDecoder(Utf8Decoder decoder) {
            this.decoder = decoder;
        }

        /**
         * Decode the next chunk.
         *
         * @param bytes  The bytes.
         * @param stream Whether more chunks follow. If not (the default), an incomplete sequence is an error (U+FFFD or
         *               an exception) and the decoder starts a new stream.
         * @return The text of this chunk.
         * @throws ScriptException If the decoder is {@code fatal} and the bytes are not valid UTF-8, or if the text would
         *                         be longer than the engine's string limit.
         */
        @ScriptFunction
        public String decode(ByteBuffer bytes, Optional<Boolean> stream) throws ScriptException {
            var array = toArray(bytes);
            try {
                return checkString(decoder.decode(array, 0, array.length, stream.orElse(false)));
            } catch (CodecException e) {
                throw error(e);
            }
        }
    }

    // ── Latin-1 and windows-1252 ────────────────────────────────────────────

    /**
     * Decode ISO-8859-1: every byte is the code unit of the same value ("binary strings", Node's {@code latin1}).
     *
     * @param bytes The bytes.
     * @return The string.
     * @throws ScriptException If the string would be longer than the engine's string limit.
     */
    @ScriptFunction
    public final String latin1Decode(ByteBuffer bytes) throws ScriptException {
        checkLength(bytes.remaining());
        return SingleByte.decodeLatin1(bytes);
    }

    /**
     * Encode ISO-8859-1 as Node's {@code latin1} does: the low byte of every code unit.
     *
     * @param text The string.
     * @return The bytes.
     * @throws ScriptException If the result would be larger than the engine's {@code ArrayBuffer} limit.
     */
    @ScriptFunction
    public final byte[] latin1Encode(String text) throws ScriptException {
        checkBytes(text.length());
        return SingleByte.encodeLatin1(text);
    }

    /**
     * Decode windows-1252, which the WHATWG Encoding Standard uses for the labels {@code latin1}, {@code iso-8859-1},
     * {@code ascii}, ….
     *
     * @param bytes The bytes.
     * @return The string.
     * @throws ScriptException If the string would be longer than the engine's string limit.
     */
    @ScriptFunction
    public final String windows1252Decode(ByteBuffer bytes) throws ScriptException {
        checkLength(bytes.remaining());
        return SingleByte.decodeWindows1252(bytes);
    }

    /**
     * Encode windows-1252. Code points it cannot represent become {@code ?}.
     *
     * @param text The string.
     * @return The bytes.
     * @throws ScriptException If the result would be larger than the engine's {@code ArrayBuffer} limit.
     */
    @ScriptFunction
    public final byte[] windows1252Encode(String text) throws ScriptException {
        checkBytes(text.length());
        return SingleByte.encodeWindows1252(text);
    }

    // ── base64 and hex ──────────────────────────────────────────────────────

    /**
     * Encode bytes as base64 or base64url ({@code Uint8Array.prototype.toBase64}).
     *
     * @param bytes   The bytes.
     * @param options The alphabet and padding.
     * @return The text.
     * @throws ScriptException If the alphabet is unknown or the text would be longer than the engine's string limit.
     * @cc-r.options
     */
    @ScriptFunction
    public final String base64Encode(ByteBuffer bytes, Optional<Base64EncodeOptions> options) throws ScriptException {
        var url = isUrl(options.map(Base64EncodeOptions::alphabet).orElse(null));
        var padding = !options.map(Base64EncodeOptions::omitPadding).orElse(false);
        checkLength((bytes.remaining() + 2L) / 3 * 4);
        var array = toArray(bytes);
        return Base64.encode(array, 0, array.length, url, padding);
    }

    /**
     * Decode base64 or base64url as {@code Uint8Array.fromBase64} does.
     *
     * @param text    The text.
     * @param options The alphabet and how to treat a partial last chunk.
     * @return The bytes.
     * @throws ScriptException If the text is not valid or the result would be larger than the engine's
     *                         {@code ArrayBuffer} limit.
     * @cc-r.options
     */
    @ScriptFunction
    public final byte[] base64Decode(String text, Optional<Base64DecodeOptions> options) throws ScriptException {
        return decodeBase64(text, options).bytes();
    }

    /**
     * Like {@link #base64Decode}, but also reports how much of the text was consumed, which is less than all of it
     * with {@code lastChunkHandling: "stop-before-partial"} or when {@code maxLength} is reached
     * ({@code Uint8Array.prototype.setFromBase64}).
     *
     * @param text    The text.
     * @param options The alphabet, how to treat a partial last chunk and the most bytes to decode.
     * @return The bytes and the number of characters read.
     * @throws ScriptException If the text is not valid or the result would be larger than the engine's
     *                         {@code ArrayBuffer} limit.
     * @cc-r.options
     */
    @ScriptFunction
    public final Base64Decoded base64DecodePartial(String text, Optional<Base64DecodeOptions> options) throws ScriptException {
        var decoded = decodeBase64(text, options);
        return new Base64Decoded(decoded.bytes(), decoded.read());
    }

    /**
     * Decode base64 as {@code atob} does (the WHATWG "forgiving-base64 decode"): whitespace is ignored, padding is
     * optional and the standard alphabet is the only one.
     *
     * @param text The text.
     * @return The bytes.
     * @throws ScriptException If the text is not valid or the result would be larger than the engine's
     *                         {@code ArrayBuffer} limit.
     */
    @ScriptFunction
    public final byte[] base64DecodeForgiving(String text) throws ScriptException {
        checkBytes(maxBase64Bytes(text));
        try {
            return Base64.decodeForgiving(text);
        } catch (CodecException e) {
            throw error(e);
        }
    }

    /**
     * Encode bytes as lower-case hexadecimal ({@code Uint8Array.prototype.toHex}).
     *
     * @param bytes The bytes.
     * @return The text.
     * @throws ScriptException If the text would be longer than the engine's string limit.
     */
    @ScriptFunction
    public final String hexEncode(ByteBuffer bytes) throws ScriptException {
        checkLength(bytes.remaining() * 2L);
        return Hex.encode(bytes);
    }

    /**
     * Decode hexadecimal of either case ({@code Uint8Array.fromHex}).
     *
     * @param text The text.
     * @return The bytes.
     * @throws ScriptException If the length is odd or a character is not a hex digit, or if the result would be larger
     *                         than the engine's {@code ArrayBuffer} limit.
     */
    @ScriptFunction
    public final byte[] hexDecode(String text) throws ScriptException {
        checkBytes(text.length() / 2L);
        try {
            return Hex.decode(text);
        } catch (CodecException e) {
            throw error(e);
        }
    }

    // ── DFPWM ───────────────────────────────────────────────────────────────

    /**
     * Create a DFPWM encoder, bit-compatible with CC: Tweaked's speaker. It keeps its state between calls, so a stream
     * can be encoded in chunks (one encoder per stream).
     *
     * @return The encoder.
     */
    @ScriptFunction
    public final DfpwmEncoder createDfpwmEncoder() {
        return new DfpwmEncoder();
    }

    /**
     * Create a DFPWM decoder, bit-compatible with CC: Tweaked's speaker. It keeps its state between calls (one decoder
     * per stream).
     *
     * @return The decoder.
     */
    @ScriptFunction
    public final DfpwmDecoder createDfpwmDecoder() {
        return new DfpwmDecoder();
    }

    /** A DFPWM encoder with the state of one stream. */
    public static final class DfpwmEncoder {
        private final Dfpwm.Encoder encoder = new Dfpwm.Encoder();

        DfpwmEncoder() {
        }

        /**
         * Encode signed 8-bit PCM samples (48 kHz, mono): eight samples per output byte. A final group of fewer than
         * eight samples is padded with silence, so feed multiples of eight except at the end of the stream.
         *
         * @param samples The samples, as two's complement bytes (an {@code Int8Array}'s memory).
         * @return The DFPWM data.
         */
        @ScriptFunction
        public byte[] encode(ByteBuffer samples) {
            var array = toArray(samples);
            return encoder.encode(array, 0, array.length);
        }
    }

    /** A DFPWM decoder with the state of one stream. */
    public static final class DfpwmDecoder {
        private final Dfpwm.Decoder decoder = new Dfpwm.Decoder();

        DfpwmDecoder() {
        }

        /**
         * Decode DFPWM to signed 8-bit PCM samples (48 kHz, mono): eight samples per input byte.
         *
         * @param data The DFPWM data.
         * @return The samples, as two's complement bytes (to be viewed as an {@code Int8Array}).
         * @throws ScriptException If the result would be larger than the engine's {@code ArrayBuffer} limit.
         */
        @ScriptFunction
        public byte[] decode(ByteBuffer data) throws ScriptException {
            checkBytes(data.remaining() * 8L);
            var array = toArray(data);
            return decoder.decode(array, 0, array.length);
        }
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private static byte[] toArray(ByteBuffer buffer) {
        var array = new byte[buffer.remaining()];
        buffer.duplicate().get(array);
        return array;
    }

    /** An upper bound of the bytes {@code text} decodes to. */
    private static long maxBase64Bytes(String text) {
        return (text.length() + 3L) / 4 * 3;
    }

    private static void checkBytes(long length) throws ScriptException {
        if (length > CoreConfig.jsMaxArrayBufferSize) {
            throw new ScriptException(
                "Cannot create a buffer larger than " + CoreConfig.jsMaxArrayBufferSize + " bytes",
                Map.of("code", "ERR_BUFFER_TOO_LARGE")
            );
        }
    }

    private static void checkLength(long length) throws ScriptException {
        if (length > CoreConfig.jsMaxStringLength) {
            throw new ScriptException(
                "Cannot create a string longer than " + CoreConfig.jsMaxStringLength + " characters",
                Map.of("code", "ERR_STRING_TOO_LONG")
            );
        }
    }

    private static String checkString(String text) throws ScriptException {
        checkLength(text.length());
        return text;
    }

    private static boolean fatal(Optional<Utf8DecodeOptions> options) {
        return options.map(Utf8DecodeOptions::fatal).orElse(false);
    }

    private static boolean ignoreBom(Optional<Utf8DecodeOptions> options) {
        return options.map(Utf8DecodeOptions::ignoreBOM).orElse(false);
    }

    private static boolean isUrl(@Nullable String alphabet) throws ScriptException {
        if (alphabet == null || alphabet.equals("base64")) return false;
        if (alphabet.equals("base64url")) return true;
        throw new ScriptException("Unknown alphabet '" + alphabet + "' (expected 'base64' or 'base64url')");
    }

    private static Base64.Decoded decodeBase64(String text, Optional<Base64DecodeOptions> options) throws ScriptException {
        var url = isUrl(options.map(Base64DecodeOptions::alphabet).orElse(null));
        var handling = options.map(Base64DecodeOptions::lastChunkHandling).orElse("loose");
        var lastChunk = switch (handling) {
            case "loose" -> Base64.LastChunk.LOOSE;
            case "strict" -> Base64.LastChunk.STRICT;
            case "stop-before-partial" -> Base64.LastChunk.STOP_BEFORE_PARTIAL;
            default -> throw new ScriptException("Unknown lastChunkHandling '" + handling + "'");
        };
        var maxLength = options.map(Base64DecodeOptions::maxLength).orElse(Integer.MAX_VALUE);
        if (maxLength < 0) throw new ScriptException("maxLength must not be negative");
        checkBytes(Math.min(maxLength, maxBase64Bytes(text)));

        try {
            return Base64.decode(text, url, lastChunk, maxLength);
        } catch (CodecException e) {
            throw error(e);
        }
    }

    private static ScriptException error(CodecException e) {
        return new ScriptException(e.getMessage(), Map.of("code", e.code()));
    }
}
