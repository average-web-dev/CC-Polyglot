// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.apis;

import dev.averagewebdev.ccrhino.core.CoreConfig;
import dev.averagewebdev.ccrhino.core.computer.ComputerBootstrap;
import org.junit.jupiter.api.Test;

import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Smoke tests of the engine-internal {@code internal/codec} module on a real computer: it is there, its functions run
 * and they work inside async code. The codecs themselves are tested in {@code core.codec}; byte values are only passed
 * from one function to the next here, whatever their JS representation is.
 */
class CodecAPITest {
    private static void run(String program) {
        assertTimeoutPreemptively(ofSeconds(30), () -> ComputerBootstrap.run(program, 20));
    }

    @Test
    void functionsRun() {
        run("""
            var codec = requireInternal('internal/codec');
            var names = ['utf8Encode', 'utf8Decode', 'createUtf8Decoder', 'latin1Decode', 'latin1Encode',
                'windows1252Decode', 'windows1252Encode', 'base64Encode', 'base64Decode', 'base64DecodePartial',
                'base64DecodeForgiving', 'hexEncode', 'hexDecode', 'createDfpwmEncoder', 'createDfpwmDecoder'];
            names.forEach(function (name) { assert(typeof codec[name] === 'function', name); });

            var text = 'h\\u00e9llo \\u20ac \\ud83d\\ude00';
            assert(codec.utf8Decode(codec.utf8Encode(text)) === text, 'utf-8');
            assert(codec.hexEncode(codec.utf8Encode('A\\u00e9')) === '41c3a9', 'utf-8 bytes');
            assert(codec.hexEncode(codec.utf8Encode('\\ud800')) === 'efbfbd', 'lone surrogate');
            assert(codec.latin1Decode(codec.latin1Encode('caf\\u00e9')) === 'caf\\u00e9', 'latin1');
            assert(codec.windows1252Decode(codec.hexDecode('80')) === '\\u20ac', 'windows-1252');
            assert(codec.hexEncode(codec.windows1252Encode('\\u20ac')) === '80', 'windows-1252 encode');

            var foo = codec.utf8Encode('foobar');
            assert(codec.base64Encode(foo) === 'Zm9vYmFy', 'base64');
            assert(codec.base64Encode(codec.hexDecode('fbff'), { alphabet: 'base64url', omitPadding: true }) === '-_8', 'base64url');
            assert(codec.hexEncode(codec.base64Decode('Zm9vYmFy')) === '666f6f626172', 'base64 decode');
            assert(codec.hexEncode(codec.base64Decode('Zg', { lastChunkHandling: 'loose' })) === '66', 'loose');
            assert(codec.hexEncode(codec.base64DecodeForgiving(' Zm9v YmFy ')) === '666f6f626172', 'forgiving');
            var partial = codec.base64DecodePartial('Zm9vYg', { lastChunkHandling: 'stop-before-partial' });
            assert(partial.read === 4 && codec.hexEncode(partial.bytes) === '666f6f', 'partial');

            var decoder = codec.createUtf8Decoder();
            var first = decoder.decode(codec.hexDecode('e282'), true);
            assert(first === '', 'incomplete sequence is kept');
            assert(decoder.decode(codec.hexDecode('ac'), false) === '\\u20ac', 'completed by the next chunk');
            """);
    }

    @Test
    void errorsCarryACode() {
        run("""
            var codec = requireInternal('internal/codec');
            function codeOf(fn) { try { fn(); } catch (e) { return e.code; } return 'no error'; }
            assert(codeOf(function () { codec.hexDecode('abc'); }) === 'ERR_INVALID_HEX', 'hex');
            assert(codeOf(function () { codec.base64DecodeForgiving('a'); }) === 'ERR_INVALID_BASE64', 'base64');
            assert(codeOf(function () { codec.base64Decode('Zg', { lastChunkHandling: 'strict' }); }) === 'ERR_INVALID_BASE64', 'strict');
            assert(codeOf(function () { codec.utf8Decode(codec.hexDecode('ff'), { fatal: true }); }) === 'ERR_ENCODING_INVALID_ENCODED_DATA', 'fatal');
            var lenient = codec.utf8Decode(codec.hexDecode('ff'), { fatal: false });
            assert(lenient === '\\ufffd', 'replacement');
            """);
    }

    @Test
    void dfpwmKeepsItsStateBetweenCalls() {
        run("""
            var codec = requireInternal('internal/codec');
            var silence = codec.hexDecode('00'.repeat(64));
            var encoder = codec.createDfpwmEncoder();
            var data = encoder.encode(silence);
            assert(data.length === 8, 'eight samples per byte');
            var decoder = codec.createDfpwmDecoder();
            var pcm = decoder.decode(data);
            assert(pcm.length === 64, 'and back');
            assert(codec.hexEncode(codec.createDfpwmDecoder().decode(data)) === codec.hexEncode(pcm), 'same stream, same result');
            """);
    }

    @Test
    void workInsideAsyncCode() {
        ComputerBootstrap.assumeTopLevelAwait();
        run("""
            var async = require('async');
            var codec = requireInternal('internal/codec');
            await async.run(function* () {
                yield Promise.resolve();
                var bytes = codec.utf8Encode('async');
                assert(codec.utf8Decode(bytes) === 'async', 'in a generator');
                assert(codec.hexEncode(bytes) === '6173796e63', 'hex in a generator');
            });
            Promise.resolve().then(function () {
                assert(codec.base64Encode(codec.utf8Encode('x')) === 'eA==', 'in a promise job');
            });
            export {};
            """);
    }

    private static void runWithLimits(int stringLength, int bufferSize, String program) {
        var oldString = CoreConfig.jsMaxStringLength;
        var oldBuffer = CoreConfig.jsMaxArrayBufferSize;
        CoreConfig.jsMaxStringLength = stringLength;
        CoreConfig.jsMaxArrayBufferSize = bufferSize;
        try {
            run(program);
        } finally {
            CoreConfig.jsMaxStringLength = oldString;
            CoreConfig.jsMaxArrayBufferSize = oldBuffer;
        }
    }

    @Test
    void textResultsRespectTheStringLimit() {
        runWithLimits(2048, 8192, """
            var codec = requireInternal('internal/codec');
            function codeOf(fn) { try { fn(); } catch (e) { return e.code; } return 'no error'; }
            var big = new Uint8Array(3000);
            assert(codeOf(function () { codec.hexEncode(big); }) === 'ERR_STRING_TOO_LONG', 'hex');
            assert(codeOf(function () { codec.base64Encode(big); }) === 'ERR_STRING_TOO_LONG', 'base64');
            assert(codeOf(function () { codec.latin1Decode(big); }) === 'ERR_STRING_TOO_LONG', 'latin1');
            assert(codeOf(function () { codec.windows1252Decode(big); }) === 'ERR_STRING_TOO_LONG', 'windows-1252');
            assert(codeOf(function () { codec.utf8Decode(big); }) === 'ERR_STRING_TOO_LONG', 'utf-8');
            assert(codeOf(function () { codec.createUtf8Decoder().decode(big, false); }) === 'ERR_STRING_TOO_LONG', 'utf-8 stream');
            assert(codec.hexEncode(new Uint8Array(1000)).length === 2000, 'below the limit');
            assert(codec.utf8Decode(new Uint8Array(2048)).length === 2048, 'at the limit');
            """);
    }

    @Test
    void byteResultsRespectTheArrayBufferLimit() {
        runWithLimits(8192, 1024, """
            var codec = requireInternal('internal/codec');
            function codeOf(fn) { try { fn(); } catch (e) { return e.code; } return 'no error'; }
            assert(codeOf(function () { codec.hexDecode('00'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'hex');
            assert(codeOf(function () { codec.base64Decode('A'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'base64');
            assert(codeOf(function () { codec.base64DecodeForgiving('A'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'forgiving');
            assert(codeOf(function () { codec.base64DecodePartial('A'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'partial');
            assert(codeOf(function () { codec.utf8Encode('a'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'utf-8');
            assert(codeOf(function () { codec.utf8Encode('\u20ac'.repeat(400)); }) === 'ERR_BUFFER_TOO_LARGE', 'utf-8, three bytes each');
            assert(codeOf(function () { codec.latin1Encode('a'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'latin1');
            assert(codeOf(function () { codec.windows1252Encode('a'.repeat(2000)); }) === 'ERR_BUFFER_TOO_LARGE', 'windows-1252');
            assert(codeOf(function () { codec.createDfpwmDecoder().decode(new Uint8Array(200)); }) === 'ERR_BUFFER_TOO_LARGE', 'dfpwm');
            assert(codec.createDfpwmDecoder().decode(new Uint8Array(128)).length === 1024, 'dfpwm at the limit');
            assert(codec.utf8Encode('\u20ac'.repeat(341)).length === 1023, 'utf-8 below the limit');
            assert(codec.base64Decode('A'.repeat(1000)).length === 750, 'base64 below the limit');
            """);
    }
}
