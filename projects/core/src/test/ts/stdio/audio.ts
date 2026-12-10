// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `audio/dfpwm`, the `audio` module and the global `Audio` (M9, 17.35 – 17.37) against two fake speakers on the left
// and right (StdioLibraryTest; FakeSpeaker takes one chunk at a time and reports room after 20 / 60 ms, and logs what
// it is given as `note …`, `sound …`, `audio <samples> <volume>` and `stop`).

import * as prelude from './prelude';
import audio from 'audio';
import audioPromises from 'audio/promises';
import dfpwm from 'audio/dfpwm';
import fs from 'fs';
import peripheral from 'peripheral';
import { spawnSync } from 'child_process';

const eq = prelude.eq, throws = prelude.throws;

function same(actual: unknown, expected: unknown, message?: string): void {
    eq(JSON.stringify(actual), JSON.stringify(expected), message);
}

/** The next event of `type`. */
function next(target: EventTarget, type: string): Promise<Event> {
    return new Promise((resolve) => target.addEventListener(type, resolve, { once: true }));
}

const log = (id: string): string[] => peripheral.call(id, 'log') as string[];

function sine(samples: number, period = 48): Int8Array {
    let pcm = new Int8Array(samples);
    for (let i = 0; i < samples; i++) pcm[i] = Math.round(Math.sin(i * 2 * Math.PI / period) * 100);
    return pcm;
}

function bytesEqual(a: Uint8Array, b: Uint8Array): boolean {
    if (a.length !== b.length) return false;
    for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return false;
    return true;
}

// ── audio/dfpwm ──
eq(dfpwm.SAMPLE_RATE, 48000);
{
    let pcm = sine(4096);
    let encoded = dfpwm.encode(pcm);
    eq(encoded instanceof Uint8Array, true);
    eq(encoded.length, 512, '8 samples per byte');
    let decoded = dfpwm.decode(encoded);
    eq(decoded instanceof Int8Array, true);
    eq(decoded.length, 4096);

    // The round trip follows the signal: after the filter has settled, the error is small against the amplitude.
    let error = 0;
    for (let i = 2048; i < 4096; i++) error += Math.abs(decoded[i] - pcm[i]);
    eq(error / 2048 < 40, true, 'mean error ' + error / 2048);

    // Chunks of any size give the same bytes as one call.
    let encoder = new dfpwm.Encoder();
    let parts: Uint8Array[] = [];
    for (let start = 0; start < pcm.length;) {
        let size = Math.min(pcm.length - start, [5, 64, 13, 800][parts.length % 4]);
        parts.push(encoder.encode(pcm.subarray(start, start + size)));
        start += size;
    }
    parts.push(encoder.flush());
    let joined = new Uint8Array(512);
    let at = 0;
    for (let part of parts) { joined.set(part, at); at += part.length; }
    eq(at, 512);
    eq(bytesEqual(joined, encoded), true, 'streaming encoder equals one-shot');

    let decoder = new dfpwm.Decoder();
    let first = decoder.decode(encoded.subarray(0, 100));
    let second = decoder.decode(encoded.subarray(100));
    eq(first.length, 800);
    eq(bytesEqual(new Uint8Array(first.buffer, first.byteOffset, first.length), new Uint8Array(decoded.buffer, 0, 800)), true, 'decoder keeps its state');
    eq(second.length, 4096 - 800);

    // A partial last group is padded: 3 samples are a byte.
    eq(dfpwm.encode(new Int8Array(3)).length, 1);
    eq(new dfpwm.Encoder().flush().length, 0);
    eq(dfpwm.encode(new Int8Array(0)).length, 0);
    eq(dfpwm.decode(new Uint8Array(0)).length, 0);
    throws(() => dfpwm.encode([1, 2, 3] as any), 'ERR_INVALID_ARG_TYPE');
    throws(() => dfpwm.decode('x' as any), 'ERR_INVALID_ARG_TYPE');
    eq(dfpwm.decode(new Uint8Array([0x55, 0xaa]).buffer as any).length, 16, 'an ArrayBuffer is accepted');
}

// ── speakers, notes, sounds ──
same(audio.speakers(), ['speaker_left', 'speaker_right']);
same(audio.speakers('left'), ['speaker_left'], 'a side');
same(audio.speakers(['speaker_right', 'right']), ['speaker_right'], 'once per speaker');
eq(throws(() => audio.speakers('nothing')).message, 'nothing: No such device');
eq(throws(() => audio.speakers('nothing'), 'ERR_NO_SPEAKER').code, 'ERR_NO_SPEAKER');
eq(throws(() => audio.speakers('top')).message, 'top: Not a speaker');

same(await audioPromises.playNote('harp'), { success: true });
same(log('speaker_left'), ['note harp 1 12'], 'defaults: pitch 12, volume 1');
same(log('speaker_right'), ['note harp 1 12'], 'every speaker');
await audioPromises.playNote('bass', { pitch: 6, volume: 2, speakers: 'right' });
same(log('speaker_left').length, 1);
same(log('speaker_right')[1], 'note bass 2 6', 'speakers picks the speaker');
same(await audioPromises.playSound('block.note_block.pling'), { success: true });
same(log('speaker_left')[1], 'sound block.note_block.pling 1 1');
same(await audioPromises.playSound('a.busy', { speakers: ['left', 'right'] }), { success: false, reason: 'Another sound is already playing' }, 'the first failure');
await prelude.rejects(audioPromises.playNote(1 as any), 'ERR_INVALID_ARG_TYPE');
await prelude.rejects(audioPromises.playNote('harp', { pitch: 'high' as any }), 'ERR_INVALID_ARG_TYPE');
await prelude.rejects(audioPromises.playSound('x', 5 as any), 'ERR_INVALID_ARG_TYPE');
same((await audioPromises.playNote('flute', { speakers: 'left' })), { success: true });
eq(log('speaker_left')[log('speaker_left').length - 1], 'note flute 1 12');
await audioPromises.stop();
eq(log('speaker_left').slice(-1)[0], 'stop');
eq(log('speaker_right').slice(-1)[0], 'stop');
await audioPromises.stop({ speakers: 'left' });
eq(log('speaker_left').length - log('speaker_right').length, 1, 'only the left speaker stopped');

// ── Audio: construction and errors ──
eq(typeof Audio, 'function');
eq(audio.Audio, Audio);
{
    let a = new Audio();
    eq(a.src, '');
    eq(a.paused, true);
    eq(a.ended, false);
    eq(a.loop, false);
    eq(a.muted, false);
    eq(a.volume, 1);
    eq(a.currentTime, 0);
    eq(Number.isNaN(a.duration), true);
    eq(a.readyState, 0);
    eq(a.error, null);
    eq(a.playbackRate, 1);
    eq(a.onended, null);
    eq(a instanceof EventTarget, true);
    eq(Object.prototype.toString.call(a), '[object HTMLAudioElement]');
    eq((throws(() => { a.volume = 2; }) as any).name, 'IndexSizeError');
    eq((throws(() => { a.volume = -0.1; }) as any).name, 'IndexSizeError');
    a.volume = 0.5;
    eq(a.volume, 0.5);
    throws(() => { a.currentTime = NaN; });
    throws(() => { a.srcObject = 'bytes' as any; }, 'ERR_INVALID_ARG_TYPE');
    let rejected = (await a.play().then(() => 'played', (e) => e));
    eq(rejected instanceof DOMException && rejected.name, 'NotSupportedError', 'no source');
    eq((throws(() => new Audio('ftp://host/x.dfpwm')) as any).name, 'NotSupportedError', 'a scheme that is not http(s)');
}

// A file that is no audio: the error event and a rejected play().
fs.writeFileSync('/song.ogg', 'OggS' + 'x'.repeat(100));
fs.writeFileSync('/odd.wav', Uint8Array.from('RIFF\x24\x00\x00\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x02\x00\x44\xac\x00\x00\x10\xb1\x02\x00\x04\x00\x10\x00data\x00\x00\x00\x00', (c) => c.charCodeAt(0)));
{
    let a = new Audio('/song.ogg');
    let code = new Promise<MediaError | null>((resolve) => a.addEventListener('error', () => resolve(a.error)));
    let error = (await code)!;
    eq(error instanceof MediaError, true);
    eq(error.code, MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED);
    eq(/Ogg audio is not supported/.test(error.message), true, error.message);
    eq((await a.play().then(() => 'played', (e) => e)).name, 'NotSupportedError');
    eq(a.paused, true);

    let wav = new Audio('/odd.wav');
    eq((await next(wav, 'error')).type, 'error');
    eq(/mono 48 kHz audio; this WAV has 2 channel\(s\), 44100 Hz and 16 bits/.test(wav.error!.message), true, wav.error!.message);

    let missing = new Audio('/nothing.dfpwm');
    await next(missing, 'error');
    eq(/ENOENT|No such file/i.test(missing.error!.message), true, missing.error!.message);

    let empty = new Audio(new Uint8Array(0));
    eq(empty.src, '');
    await next(empty, 'error');
    eq(empty.error!.message, 'The audio data is empty');
}

// ── Audio: playing ──
// Two chunks (8 KiB of DFPWM, 65536 samples, are one chunk) and a bit.
const sound = dfpwm.encode(sine(65536 * 2 + 4000));
fs.writeFileSync('/music.dfpwm', sound);
fs.mkdirSync('/lib', { recursive: true });

{
    let a = new Audio('/music.dfpwm');
    let order: string[] = [];
    for (let type of ['loadstart', 'durationchange', 'loadedmetadata', 'loadeddata', 'canplay', 'play', 'playing', 'pause', 'timeupdate', 'ended']) {
        a.addEventListener(type, () => order.push(type));
    }
    eq(a.src, '/music.dfpwm');
    await next(a, 'canplaythrough');
    eq(a.readyState, 4);
    eq(a.duration, (65536 * 2 + 4000) / 48000);
    eq(a.currentTime, 0);
    eq(order.join(), 'loadstart,durationchange,loadedmetadata,loadeddata,canplay');
    a.volume = 0.5;

    let done = next(a, 'ended');
    let promise = a.play();
    eq(promise instanceof Promise, true);
    eq(a.paused, false, 'paused is false right away');
    eq((await promise), undefined, 'play() resolves with undefined once the sound started');
    await done;
    eq(a.ended, true);
    eq(a.paused, true);
    eq(a.currentTime, a.duration);
    eq(order.slice(5).filter((type) => type !== 'timeupdate').join(), 'play,playing,pause,ended');

    // Both speakers got the same chunks, in order, at the volume.
    let left = log('speaker_left').filter((line) => line.startsWith('audio'));
    let right = log('speaker_right').filter((line) => line.startsWith('audio'));
    same(left, ['audio 65536 0.5', 'audio 65536 0.5', 'audio 4000 0.5']);
    same(right, left, 'in sync');

    // Playing again after the end starts over.
    let before = log('speaker_left').length;
    let again = next(a, 'ended');
    await a.play();
    eq(a.ended, false);
    await again;
    eq(log('speaker_left').length - before >= 3, true);
}

// Playing from the end starts over; play() always settles.
{
    let a = new Audio(sound.subarray(0, 8192 + 100));
    await next(a, 'canplay');
    a.currentTime = a.duration;
    eq(a.currentTime, a.duration);
    let before = log('speaker_left').filter((line) => line.startsWith('audio')).length;
    let ended = next(a, 'ended');
    eq((await a.play()), undefined, 'play() at the end resolves');
    await ended;
    same(log('speaker_left').filter((line) => line.startsWith('audio')).slice(before), ['audio 65536 1', 'audio 800 1'], 'it played from the start');
}

// A WAV without samples cannot be played.
fs.writeFileSync('/empty.wav', Uint8Array.from('RIFF\x24\x00\x00\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x01\x00\x80\xbb\x00\x00\x80\xbb\x00\x00\x01\x00\x08\x00data\x00\x00\x00\x00', (c) => c.charCodeAt(0)));
{
    let a = new Audio('/empty.wav');
    await next(a, 'error');
    eq(a.error!.message, 'The WAV file has no audio data');
    eq((await a.play().then(() => 'played', (e) => e)).name, 'NotSupportedError');
}

// A missing speaker fails that play(), but does not lock the element.
{
    let a = new Audio(sound.subarray(0, 100));
    a.speakers = 'nothing';
    eq((await a.play().then(() => 'played', (e) => e)).name, 'NotSupportedError');
    eq(a.error, null);
    a.speakers = [];
    eq((await a.play()), undefined, 'plays once there is a speaker');
}

// Choosing speakers, pausing, resuming, seeking.
{
    let a = new Audio('/music.dfpwm', { speakers: 'speaker_right' });
    eq(a.speakers.join(), 'speaker_right');
    let before = log('speaker_left').length;
    await a.play();
    eq(log('speaker_right').slice(-1)[0].startsWith('audio 65536'), true, 'the right speaker plays');
    eq(log('speaker_left').length, before, 'the left one does not');
    a.pause();
    eq(a.paused, true);
    eq(a.currentTime >= 0 && a.currentTime < a.duration, true);
    await next(a, 'pause');
    // `stop` reaches the speaker.
    let stops = 0;
    for (let i = 0; i < 40 && stops === 0; i++) {
        await new Promise((resolve) => setTimeout(resolve, 50));
        stops = log('speaker_right').filter((line) => line === 'stop').length;
    }
    eq(stops >= 1, true, 'pause stops the speaker');

    // Resume and seek: the new run starts at the position.
    a.currentTime = 2.5;
    eq(a.currentTime, 2.5);
    let n = log('speaker_right').filter((line) => line.startsWith('audio')).length;
    await a.play();
    let chunks = log('speaker_right').filter((line) => line.startsWith('audio'));
    eq(chunks.length > n, true);
    // 2.5 s are 120000 samples: the rest of the sound (about 15000 samples) is a chunk of 11072 samples.
    eq(chunks[n], 'audio ' + (65536 * 2 + 4000 - 120000) + ' 1');
    a.pause();

    let paused = new Audio('/music.dfpwm');
    await next(paused, 'canplay');
    let interrupted = paused.play();
    paused.pause();
    let reason = (await interrupted.then(() => 'played', (e) => e));
    eq(reason instanceof DOMException && reason.name, 'AbortError', 'pause() before the sound started');
}

// Bytes as the source, loop, mute, the player errors.
{
    let a = new Audio(sound.subarray(0, 8192 + 100));
    eq(a.src, '');
    eq(a.srcObject instanceof Uint8Array, true);
    a.loop = true;
    a.muted = true;
    let volumes = '';
    await a.play();
    await new Promise((resolve) => setTimeout(resolve, 600));
    eq(a.paused, false, 'a looping sound plays on');
    eq(a.ended, false);
    eq(a.currentTime < a.duration, true);
    a.pause();
    volumes = log('speaker_left').filter((line) => line.startsWith('audio')).slice(-2).join();
    eq(/ 0$|0,audio .* 0$/.test(volumes) || volumes.endsWith(' 0'), true, 'muted: volume 0 (' + volumes + ')');
    eq(log('speaker_left').filter((line) => line.startsWith('audio 800')).length >= 1, true, 'the loop wraps around');
}

// A program that plays keeps its job alive until the sound ends; ending it stops the speakers.
fs.writeFileSync('/lib/play.js', `
exports.main = function (args) {
    var a = new Audio(require('fs').readFileSync('/music.dfpwm').subarray(0, 8192 * 2));
    a.addEventListener('ended', function () { console.log('ended'); });
    a.play().then(function () {
        console.log('started');
        if (args[0] === 'exit') process.exit(4);
    });
};`);
{
    if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');
    let result = spawnSync('/lib/play.js', ['wait'], { stdio: 'pipe' });
    eq(result.stdout, 'started\nended\n', 'the job stays alive until the sound ended; ' + result.stderr);
    eq(result.status, 0);

    let stops = log('speaker_left').filter((line) => line === 'stop').length;
    let exited = spawnSync('/lib/play.js', ['exit'], { stdio: 'pipe' });
    eq(exited.stdout, 'started\n');
    eq(exited.status, 4);
    // The speakers were told to stop as the program ended.
    for (let i = 0; i < 40 && log('speaker_left').filter((line) => line === 'stop').length === stops; i++) {
        await new Promise((resolve) => setTimeout(resolve, 50));
    }
    eq(log('speaker_left').filter((line) => line === 'stop').length > stops, true, 'process.exit stops the speaker');
}

// ── speaker and dj ──
{
    const run = (program: string, ...args: string[]) => {
        let result = spawnSync('/rom/lang/js/os/bin/' + program, args, { stdio: 'pipe' });
        return { status: result.status, out: result.stdout as string, err: result.stderr as string };
    };
    const count = (id: string) => log(id).length;
    let before = count('speaker_left');

    eq(run('speaker', '--help').out.startsWith('Usage: speaker <command>'), true);
    eq(run('speaker').status, 2, 'usage');
    eq(run('speaker', 'play').status, 2);
    eq(run('speaker', 'play', 'x', '--bogus').err.split('\n')[0], "speaker: play: unknown option '--bogus'");
    eq(run('speaker', 'play', 'x', '-v').err.split('\n')[0], "speaker: play: option '-v' needs a value");
    eq(run('speaker', 'play', 'x', '-v', 'loud').err.split('\n')[0], "speaker: play: option '-v': 'loud' is not a number");
    eq(run('speaker', 'play', '/music.dfpwm', '-v', '2').err, 'speaker: 2: The volume is 0 to 1\n');

    same(run('speaker', 'list'), { status: 0, out: 'speaker_left\nspeaker_right\n', err: '' });
    eq(run('speaker', 'list', '-s', 'right').out, 'speaker_right\n');
    eq(run('speaker', 'list', '-s', 'nothing').err, 'speaker: nothing: No such device\n');

    eq(run('speaker', 'note', 'harp', '6', '-v', '2').status, 0);
    eq(log('speaker_left')[before], 'note harp 2 6');
    eq(run('speaker', 'note', 'harp', '-s', 'left').status, 0);
    eq(log('speaker_left')[before + 1], 'note harp 1 12');
    eq(run('speaker', 'sound', 'x.y.busy').err, 'speaker: Another sound is already playing\n');
    eq(run('speaker', 'sound', 'x.y', '-p', '2').status, 0);
    eq(log('speaker_right').slice(-1)[0], 'sound x.y 1 2');
    eq(run('speaker', 'stop', '-s', 'left').status, 0);
    eq(log('speaker_left').slice(-1)[0], 'stop');

    // play: a missing file, an unsupported one, then the real thing (the job ends with the sound).
    let missing = run('speaker', 'play', '/nothing.dfpwm');
    eq(missing.status, 1);
    eq(/^speaker: \/nothing\.dfpwm: [^\n]*(ENOENT|No such file)[^\n]*\n$/i.test(missing.err), true, 'reported once: ' + missing.err);
    let ogg = run('speaker', 'play', '/song.ogg');
    eq(ogg.status, 1);
    eq(ogg.err, 'speaker: /song.ogg: Ogg audio is not supported: convert it to DFPWM or to mono 48 kHz PCM WAV '
        + '(ffmpeg -i in -ac 1 -ar 48000 -c:a pcm_u8 out.wav)\n', 'reported once');
    let chunks = log('speaker_left').filter((line) => line.startsWith('audio')).length;
    let played = run('speaker', 'play', '/music.dfpwm', '-v', '0.25');
    eq(played.status, 0, played.err);
    eq(log('speaker_left').filter((line) => line.startsWith('audio')).length - chunks, 3);
    eq(log('speaker_left').slice(-3)[0].endsWith(' 0.25'), true);

    // dj
    eq(run('dj').status, 2);
    eq(run('dj', 'play', 'top', 'extra').status, 2);
    eq(run('dj', 'play', 'left').err, 'dj: left: No disk drive\n');
    eq(run('dj', 'play', 'bottom').err, 'dj: bottom: No music disc\n');
    same(run('dj', 'play'), { status: 1, out: '', err: 'dj: Several drives with a music disc (drive_front, drive_top): name one\n' });
    same(run('dj', 'play', 'top'), { status: 0, out: 'Playing C418 - far\n', err: '' });
    same(log('drive_top'), ['play']);
    same(log('drive_front'), []);
    same(log('drive_bottom'), []);
    eq(run('dj', 'stop').status, 0);
    same(log('drive_top'), ['play', 'stop']);
    same(log('drive_bottom'), ['stop'], 'stop reaches every drive');
    same(log('drive_front'), ['stop']);
    eq(run('dj', 'stop', 'bottom').status, 0);
    same(log('drive_bottom'), ['stop', 'stop']);
}

export {};
