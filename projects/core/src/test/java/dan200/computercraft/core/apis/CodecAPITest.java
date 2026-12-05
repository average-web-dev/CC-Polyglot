// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.apis;

import dan200.computercraft.core.computer.ComputerBootstrap;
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
            var codec = require('internal/codec');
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
            var codec = require('internal/codec');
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
            var codec = require('internal/codec');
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
        run("""
            var async = require('async');
            var codec = require('internal/codec');
            async.run(function* () {
                yield Promise.resolve();
                var bytes = codec.utf8Encode('async');
                assert(codec.utf8Decode(bytes) === 'async', 'in a generator');
                assert(codec.hexEncode(bytes) === '6173796e63', 'hex in a generator');
            });
            Promise.resolve().then(function () {
                assert(codec.base64Encode(codec.utf8Encode('x')) === 'eA==', 'in a promise job');
            });
            """);
    }
}
