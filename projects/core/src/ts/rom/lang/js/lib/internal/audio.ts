// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/audio.ts — the HTML media element API (`Audio`, `MediaError`) over the computer's speakers.
// Installed lazily by /rom/lang/js/lib/internal/globals; also exported by the `audio` module.
//
//   let audio = new Audio('/music/song.dfpwm');     // a path, an http(s) URL, or DFPWM / WAV bytes
//   audio.volume = 0.5;
//   audio.addEventListener('ended', () => process.exit());
//   await audio.play();                              // resolves when the sound starts
//
// Streaming runs in the background: the sound is decoded and handed to the speakers chunk by chunk, each chunk when the
// speakers report room (`speaker_audio_empty`), through the promise flavour of `peripheral`, so nothing here blocks the
// caller. All speakers of a play get every chunk at the same moment (so they stay in sync); by default that is every
// speaker of the computer, `speakers` picks some. While a sound plays it keeps the program alive; if the program ends
// (Ctrl+C, `process.exit`, an error) the speakers are stopped.
//
// Differences from a browser: the formats are DFPWM and mono 48 kHz PCM WAV (see audio_track); `playbackRate` is always
// 1; `src` is resolved against the working directory (paths) or fetched (http: / https:); the sound can only come from
// a speaker, so `play()` rejects with `NotSupportedError` when there is none. `volume` is the speaker's volume (1 =
// normal); it takes effect with the next chunk, a second or two later.
//
// Limits: a file or a response body is read completely before the sound plays (so it has to fit into memory and the
// engine's ArrayBuffer limit, `CoreConfig`); only the decoding is streamed. The speakers have no arbitration: two `Audio`
// objects (or programs) on one speaker interleave their chunks, and `pause()` of one stops what the other plays too.
// A program stopped with Ctrl+Z (SIGTSTP) does not stop the speakers: they play their buffer out and go silent, and the
// sound goes on from the next chunk when the program continues; `paused` stays false.

import events from 'internal/events';
import loop from 'internal/loop';
import peripheral from 'peripheral';
import peripheralPromises from 'peripheral/promises';
import fsPromises from 'fs/promises';
import * as timers from '/rom/lang/js/lib/timers';
import { resolve } from '/rom/lang/js/lib/resolve';
import { SAMPLE_RATE } from '/rom/lang/js/lib/audio/dfpwm';
import { DOMException, Event, EventTarget, defineEventHandlers } from '/rom/lang/js/lib/internal/dom';
import { Track, UnsupportedFormatError, createTrack } from '/rom/lang/js/lib/internal/audio_track';
import { ERR_INVALID_ARG_TYPE } from '/rom/lang/js/lib/internal/errors';
import { validateNumber, validateObject, validateString } from '/rom/lang/js/lib/internal/validators';
import { MS_PER_TICK } from '/rom/lang/js/lib/internal/constants';

const TIME_UPDATE_MS = 250;
/** How long to wait for `speaker_audio_empty` before asking again (the event could be lost when a speaker is detached). */
const EMPTY_TIMEOUT_MS = 2000;
/** The speaker applies a stop on its next server tick: audio sent sooner would be thrown away with the old. */
const STOP_SETTLE_TICKS = 2;
const BUFFER_FULL = 'Audio buffer is full';

export class MediaError {
    static readonly MEDIA_ERR_ABORTED = 1;
    static readonly MEDIA_ERR_NETWORK = 2;
    static readonly MEDIA_ERR_DECODE = 3;
    static readonly MEDIA_ERR_SRC_NOT_SUPPORTED = 4;

    readonly #code: number;
    readonly #message: string;

    constructor(code: number, message = '') {
        this.#code = code;
        this.#message = message;
    }

    get code(): number { return this.#code; }
    get message(): string { return this.#message; }
    get [Symbol.toStringTag](): string { return 'MediaError'; }
}

for (let [name, value] of [['ABORTED', 1], ['NETWORK', 2], ['DECODE', 3], ['SRC_NOT_SUPPORTED', 4]] as const) {
    Object.defineProperty(MediaError.prototype, 'MEDIA_ERR_' + name, { value, enumerable: true });
}

export interface AudioOptions {
    /** Which speakers play (ids, /dev paths or sides); default: every speaker of the computer. */
    speakers?: string | readonly string[];
}

interface SpeakerResult {
    success: boolean;
    reason?: string;
}

function noSpeaker(message: string): Error {
    return Object.assign(new Error(message), { code: 'ERR_NO_SPEAKER' });
}

/** The ids of the speakers `spec` names (default: all), or an error if there are none or one is no speaker. */
export function resolveSpeakers(spec?: string | readonly string[]): string[] {
    let wanted = spec === undefined ? [] : typeof spec === 'string' ? [spec] : [...spec];
    if (wanted.length === 0) {
        let ids = peripheral.find('speaker').map((device) => device.id);
        if (ids.length === 0) throw noSpeaker('No speaker is attached');
        return ids;
    }
    let ids: string[] = [];
    for (let name of wanted) {
        let info = peripheral.get(name);
        if (info === undefined) throw noSpeaker(`${name}: No such device`);
        if (!info.types.includes('speaker')) throw noSpeaker(`${name}: Not a speaker`);
        if (!ids.includes(info.id)) ids.push(info.id);
    }
    return ids;
}

const DEFAULT_PITCH = 12;
const DEFAULT_VOLUME = 1;

/** A speaker method to call on every selected speaker (audio, audio/promises). */
export interface SpeakerCall {
    ids: string[];
    method: 'playNote' | 'playSound';
    args: unknown[];
}

function optionsOf<T extends object>(options: T | undefined): T {
    if (options === undefined) return {} as T;
    validateObject(options, 'options');
    return options;
}

/** The checked arguments of audio.playNote. */
export function noteCall(instrument: string, options?: PlayNoteOptions): SpeakerCall {
    validateString(instrument, 'instrument');
    let { pitch = DEFAULT_PITCH, volume = DEFAULT_VOLUME, speakers } = optionsOf(options);
    validateNumber(pitch, 'options.pitch');
    validateNumber(volume, 'options.volume');
    return { ids: resolveSpeakers(speakers), method: 'playNote', args: [instrument, volume, pitch] };
}

/** The checked arguments of audio.playSound. */
export function soundCall(name: string, options?: PlaySoundOptions): SpeakerCall {
    validateString(name, 'name');
    let { pitch = 1, volume = DEFAULT_VOLUME, speakers } = optionsOf(options);
    validateNumber(pitch, 'options.pitch');
    validateNumber(volume, 'options.volume');
    return { ids: resolveSpeakers(speakers), method: 'playSound', args: [name, volume, pitch] };
}

/** The speakers audio.stop stops. */
export function speakersOf(options?: AudioTargetOptions): string[] {
    return resolveSpeakers(optionsOf(options).speakers);
}

/** The first failure of the speakers, or success. */
export function firstFailure(results: Result[]): Result {
    return results.find((result) => !result.success) ?? { success: true };
}

/** Tell speakers to stop everything they play. Does not wait and never throws (a speaker may be gone). */
export function stopSpeakers(ids: readonly string[]): Promise<unknown> {
    return Promise.all(ids.map((id) => peripheralPromises.call(id, 'stop').catch(() => undefined)));
}

/** One run of the player, from `play()` (or a seek) until pause / end / failure. */
class Session {
    dead = false;
    started = false;
    /** The media time (seconds) it started at, and how much audio the speakers have been given since. */
    readonly startAt: number;
    fed = 0;
    /** When (ms, wall clock) the audio handed over so far has been played. */
    endsAt = 0;
    #wakers = new Set<() => void>();
    #empty = new Map<string, Set<() => void>>();

    constructor(readonly speakers: string[], startAt: number) {
        this.startAt = startAt;
    }

    kill(): void {
        this.dead = true;
        for (let wake of [...this.#wakers]) wake();
    }

    /** Wait `ms`, or until the session is killed. */
    sleep(ms: number): Promise<void> {
        return new Promise((resolve) => {
            let done = () => {
                timers.clearTimeout(timer);
                this.#wakers.delete(done);
                resolve();
            };
            let timer = timers.setTimeout(done, Math.max(1, ms));
            this.#wakers.add(done);
        });
    }

    /** Wait for the speaker to report room again (or a timeout, or the end of the session). */
    waitEmpty(id: string): Promise<void> {
        return new Promise((resolve) => {
            let waiting = this.#empty.get(id);
            if (waiting === undefined) this.#empty.set(id, waiting = new Set());
            let done = () => {
                timers.clearTimeout(timer);
                this.#wakers.delete(done);
                waiting!.delete(done);
                resolve();
            };
            let timer = timers.setTimeout(done, EMPTY_TIMEOUT_MS);
            this.#wakers.add(done);
            waiting.add(done);
        });
    }

    /** A speaker was detached: stop feeding it and release whatever waits for it. */
    drop(id: string): void {
        let at = this.speakers.indexOf(id);
        if (at >= 0) this.speakers.splice(at, 1);
        this.speakerEmpty(id);
    }

    speakerEmpty(id: string): void {
        for (let wake of [...(this.#empty.get(id) ?? [])]) wake();
    }
}

type Source = { kind: 'path' | 'url'; value: string } | { kind: 'data'; value: Uint8Array } | { kind: 'none' };

function bytesOf(value: unknown): Uint8Array | undefined {
    if (value instanceof Uint8Array) return value;
    if (value instanceof ArrayBuffer) return new Uint8Array(value);
    if (ArrayBuffer.isView(value)) return new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
    return undefined;
}

const SCHEME = /^([a-z][a-z0-9+.-]*):/i;

function sourceOf(value: unknown): Source {
    if (value === undefined || value === null || value === '') return { kind: 'none' };
    let bytes = bytesOf(value);
    if (bytes !== undefined) return { kind: 'data', value: bytes };
    let text = String(value);
    let scheme = SCHEME.exec(text);
    if (scheme !== null && scheme[1].length > 1) {
        let name = scheme[1].toLowerCase();
        if (name !== 'http' && name !== 'https') throw new DOMException(`The '${name}:' scheme is not supported`, 'NotSupportedError');
        return { kind: 'url', value: text };
    }
    return { kind: 'path', value: resolve(process.cwd(), text) };
}

export class Audio extends EventTarget {
    static readonly HAVE_NOTHING = 0;
    static readonly HAVE_METADATA = 1;
    static readonly HAVE_CURRENT_DATA = 2;
    static readonly HAVE_FUTURE_DATA = 3;
    static readonly HAVE_ENOUGH_DATA = 4;

    #source: Source = { kind: 'none' };
    #src = '';
    #speakers: string[] = [];
    #track: Track | null = null;
    #loaded: Promise<Track> | null = null;
    #generation = 0;
    #error: MediaError | null = null;
    /** The source could not be loaded: `play()` fails until a new source is set. */
    #loadFailed = false;
    #ready = 0;
    #paused = true;
    #ended = false;
    #loop = false;
    #muted = false;
    #volume = 1;
    #position = 0;
    #session: Session | null = null;
    #stopping: Promise<unknown> | null = null;
    #plays: { resolve: () => void; reject: (reason: unknown) => void }[] = [];

    constructor(src?: string | URL | Uint8Array | ArrayBuffer, options: AudioOptions = {}) {
        super();
        if (options !== null && typeof options === 'object' && options.speakers !== undefined) this.speakers = options.speakers;
        if (src !== undefined) this.#setSource(sourceOf(src));
    }

    // ── source ───────────────────────────────────────────────────────────────

    /** The path or URL (a relative path is resolved against the working directory at the time it is set). */
    get src(): string { return this.#src; }
    set src(value: string | URL) {
        this.#setSource(sourceOf(String(value)));
    }

    get currentSrc(): string { return this.#src; }

    /** Sound given as bytes (`Uint8Array` / `ArrayBuffer` of DFPWM or WAV data), or null. */
    get srcObject(): Uint8Array | null { return this.#source.kind === 'data' ? this.#source.value : null; }
    set srcObject(value: Uint8Array | ArrayBuffer | null) {
        if (value !== null && value !== undefined && bytesOf(value) === undefined) {
            throw new ERR_INVALID_ARG_TYPE('srcObject', ['Uint8Array', 'ArrayBuffer'], value);
        }
        this.#setSource(sourceOf(value));
    }

    /** Start (over) loading the source: any playback stops and the position goes back to the start. */
    load(): void {
        this.#setSource(this.#source);
    }

    #setSource(source: Source): void {
        this.#abortPlayback();
        this.#generation++;
        this.#source = source;
        this.#src = source.kind === 'none' || source.kind === 'data' ? '' : source.value;
        this.#track = null;
        this.#loaded = null;
        this.#error = null;
        this.#loadFailed = false;
        this.#ready = 0;
        this.#position = 0;
        this.#ended = false;
        if (source.kind === 'none') return;
        this.#queue('loadstart');
        let generation = this.#generation;
        let loaded = this.#fetchTrack(source).then((track) => {
            if (generation !== this.#generation) return track;
            this.#track = track;
            this.#ready = 4;
            this.#queue('durationchange');
            this.#queue('loadedmetadata');
            this.#queue('loadeddata');
            this.#queue('canplay');
            this.#queue('canplaythrough');
            return track;
        }, (e: unknown) => {
            if (generation === this.#generation) {
                this.#loadFailed = true;
                this.#fail(this.#mediaError(e));
            }
            throw e;
        });
        // The rejection is reported through `error` and `play()`; it must not count as unhandled.
        loaded.catch(() => undefined);
        this.#loaded = loaded;
    }

    async #fetchTrack(source: Source): Promise<Track> {
        let bytes: Uint8Array;
        if (source.kind === 'data') {
            bytes = source.value;
        } else if (source.kind === 'path') {
            bytes = await fsPromises.readFile(source.value) as Uint8Array;
        } else if (source.kind === 'url') {
            let response = await fetch(source.value);
            if (!response.ok) throw new Error(`${response.status} ${response.statusText}`.trim());
            bytes = await response.bytes();
        } else {
            throw new UnsupportedFormatError('No source');
        }
        return createTrack(bytes);
    }

    #mediaError(e: unknown): MediaError {
        let message = e instanceof Error ? e.message : String(e);
        if (e instanceof UnsupportedFormatError) return new MediaError(MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED, message);
        let network = this.#source.kind === 'url';
        return new MediaError(network ? MediaError.MEDIA_ERR_NETWORK : MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED, message);
    }

    // ── state ────────────────────────────────────────────────────────────────

    get error(): MediaError | null { return this.#error; }
    /** 0 (nothing) until the source is loaded, then 4 (enough data: all of it is in memory). */
    get readyState(): number { return this.#ready; }
    get paused(): boolean { return this.#paused; }
    get ended(): boolean { return this.#ended; }
    get seeking(): boolean { return false; }
    get duration(): number { return this.#track?.duration ?? NaN; }
    get playbackRate(): number { return 1; }
    get defaultPlaybackRate(): number { return 1; }

    get loop(): boolean { return this.#loop; }
    set loop(value: boolean) { this.#loop = Boolean(value); }

    get muted(): boolean { return this.#muted; }
    set muted(value: boolean) {
        value = Boolean(value);
        if (value === this.#muted) return;
        this.#muted = value;
        this.#queue('volumechange');
    }

    /** 0 to 1: the speaker's volume (1 is normal). */
    get volume(): number { return this.#volume; }
    set volume(value: number) {
        value = Number(value);
        if (!(value >= 0 && value <= 1)) throw new DOMException(`The volume provided (${value}) is outside the range [0, 1].`, 'IndexSizeError');
        if (value === this.#volume) return;
        this.#volume = value;
        this.#queue('volumechange');
    }

    /** The speakers that play (ids); empty: every speaker of the computer. Takes effect with the next `play()`. */
    get speakers(): string[] { return [...this.#speakers]; }
    set speakers(value: string | readonly string[] | undefined) {
        if (value === undefined || value === null) this.#speakers = [];
        else if (typeof value === 'string') this.#speakers = [value];
        else this.#speakers = [...value].map(String);
    }

    /** Where the playback is, in seconds. */
    get currentTime(): number {
        let session = this.#session;
        if (session === null || !session.started) return this.#position;
        let track = this.#track!;
        let played = session.fed - Math.max(0, session.endsAt - Date.now()) / 1000;
        let time = session.startAt + Math.max(0, played);
        if (this.#loop && track.duration > 0) return time % track.duration;
        return Math.min(time, track.duration);
    }
    set currentTime(value: number) {
        value = Number(value);
        if (!Number.isFinite(value)) throw new TypeError("Failed to set the 'currentTime' property: The provided double value is non-finite.");
        let duration = this.duration;
        let time = Math.max(0, Number.isNaN(duration) ? value : Math.min(value, duration));
        this.#queue('seeking');
        let playing = !this.#paused && this.#session !== null;
        this.#position = time;
        this.#ended = false;
        if (playing) {
            // Restart the stream at the new position.
            let track = this.#track!;
            this.#stopSession();
            this.#startSession(track);
        }
        this.#queue('timeupdate');
        this.#queue('seeked');
    }

    // ── playing ──────────────────────────────────────────────────────────────

    /**
     * Start (or continue) playing. The promise resolves once the speakers have the first audio; it rejects with a
     * `NotSupportedError` if there is nothing to play (no source, an unsupported or unreadable one, no speaker) and
     * with an `AbortError` if `pause()` or a new source comes first.
     */
    play(): Promise<void> {
        return new Promise<void>((resolve, reject) => {
            if (this.#source.kind === 'none') {
                reject(new DOMException('The element has no supported sources.', 'NotSupportedError'));
                return;
            }
            if (this.#loadFailed) {
                reject(new DOMException(this.#error!.message || 'The source could not be loaded.', 'NotSupportedError'));
                return;
            }
            try {
                // Resolve the speakers now so that a missing one is reported by this call.
                resolveSpeakers(this.#speakers);
            } catch (e) {
                reject(new DOMException((e as Error).message, 'NotSupportedError'));
                return;
            }
            if (!this.#paused && this.#session?.started) {
                resolve();
                return;
            }
            this.#plays.push({ resolve, reject });
            if (!this.#paused) return;

            this.#paused = false;
            // What is left of an earlier playback error (a load error would have rejected above).
            this.#error = null;
            this.#queue('play');
            this.#ended = false;
            let generation = this.#generation;
            this.#loaded!.then((track) => {
                if (generation !== this.#generation || this.#paused || this.#session !== null) return;
                // As in HTML, playing from the end starts over.
                if (this.#position >= track.duration) this.#position = 0;
                this.#startSession(track);
            }, (e: unknown) => {
                if (generation !== this.#generation) return;
                this.#paused = true;
                this.#rejectPlays(new DOMException(this.#error?.message || String(e), 'NotSupportedError'));
            });
        });
    }

    /** Stop playing; `currentTime` stays where it was. */
    pause(): void {
        if (this.#paused) return;
        this.#position = this.currentTime;
        this.#paused = true;
        this.#stopSession();
        this.#rejectPlays(new DOMException('The play() request was interrupted by a call to pause().', 'AbortError'));
        this.#queue('timeupdate');
        this.#queue('pause');
    }

    #startSession(track: Track): void {
        let speakers: string[];
        try {
            speakers = resolveSpeakers(this.#speakers);
        } catch (e) {
            this.#fail(new MediaError(MediaError.MEDIA_ERR_ABORTED, (e as Error).message), true);
            return;
        }
        let session = new Session(speakers, this.#position);
        this.#session = session;
        void this.#pump(session, track);
    }

    /** End the running session and stop the speakers; `#position` must be set by the caller. */
    #stopSession(): void {
        let session = this.#session;
        if (session === null) return;
        this.#session = null;
        session.kill();
        this.#stopping = stopSpeakers(session.speakers);
    }

    /** Pause without events and drop everything pending (the source is about to change). */
    #abortPlayback(): void {
        if (!this.#paused) {
            this.#paused = true;
            this.#stopSession();
            this.#rejectPlays(new DOMException('The play() request was interrupted by a new load request.', 'AbortError'));
        }
    }

    async #pump(session: Session, track: Track): Promise<void> {
        // If the program ends while this plays, the speakers must not play on: the engine calls this hook then.
        let keepAlive = loop.handle(() => { void stopSpeakers(session.speakers); });
        let onEmpty = (side: string) => session.speakerEmpty(side);
        events.on('speaker_audio_empty', onEmpty as any);
        let onDetach = (device: DeviceInfo) => session.drop(device.id);
        peripheral.on('detach', onDetach);
        let ticker = timers.setInterval(() => {
            if (!session.dead && session.started) this.#queue('timeupdate');
        }, TIME_UPDATE_MS);
        try {
            let stopping = this.#stopping;
            if (stopping !== null) {
                await stopping;
                // By ticks, not by the clock: a lagging server applies the stop late too.
                await session.sleep(STOP_SETTLE_TICKS * MS_PER_TICK);
                if (this.#stopping === stopping) this.#stopping = null;
            }
            track.seek(session.startAt);
            while (!session.dead) {
                let chunk = track.next();
                if (chunk === null) {
                    if (!this.#loop || track.duration <= 0) break;
                    track.seek(0);
                    continue;
                }
                await this.#feed(session, chunk);
                if (session.dead) return;
                let seconds = chunk.length / SAMPLE_RATE;
                session.fed += seconds;
                session.endsAt = Math.max(session.endsAt, Date.now()) + seconds * 1000;
                if (!session.started) {
                    session.started = true;
                    this.#queue('playing');
                    this.#resolvePlays();
                }
            }
            if (session.dead) return;
            // Everything is with the speakers: wait until it has been played.
            await session.sleep(session.endsAt - Date.now() + TIME_UPDATE_MS / 5);
            if (session.dead) return;
            this.#finish(session);
        } catch (e) {
            if (!session.dead) {
                let code = (e as { code?: unknown } | null)?.code === 'ERR_NO_SPEAKER' ? MediaError.MEDIA_ERR_ABORTED : MediaError.MEDIA_ERR_DECODE;
                this.#fail(new MediaError(code, e instanceof Error ? e.message : String(e)), true);
            }
        } finally {
            peripheral.off('detach', onDetach);
            timers.clearInterval(ticker);
            events.off('speaker_audio_empty', onEmpty as any);
            loop.handleClose(keepAlive);
        }
    }

    /** Give every speaker the chunk (each when it has room), so that they play the same thing at the same time. */
    async #feed(session: Session, chunk: Int8Array): Promise<void> {
        let volume = this.#muted ? 0 : this.#volume;
        await Promise.all(session.speakers.map(async (id) => {
            while (!session.dead && session.speakers.includes(id)) {
                let result: SpeakerResult;
                try {
                    result = await peripheralPromises.call(id, 'playAudio', chunk, volume) as SpeakerResult;
                } catch (e) {
                    // The speaker is gone: the others play on.
                    session.drop(id);
                    return;
                }
                if (result.success) return;
                if (result.reason !== BUFFER_FULL) throw new Error(`${id}: ${result.reason}`);
                await session.waitEmpty(id);
            }
        }));
        if (!session.dead && session.speakers.length === 0) throw noSpeaker('All speakers were detached');
    }

    #finish(session: Session): void {
        if (this.#session !== session) return;
        this.#session = null;
        this.#position = this.#track!.duration;
        this.#paused = true;
        this.#ended = true;
        this.#resolvePlays();
        this.#queue('timeupdate');
        this.#queue('pause');
        this.#queue('ended');
    }

    /** Playback or loading failed: report it, and pause if it was playing. */
    #fail(error: MediaError, playing = false): void {
        this.#error = error;
        if (playing) {
            this.#position = this.currentTime;
            this.#stopSession();
            this.#paused = true;
            this.#rejectPlays(new DOMException(error.message, 'NotSupportedError'));
            this.#queue('pause');
        } else if (!this.#paused) {
            this.#paused = true;
        }
        this.#queue('error');
    }

    #resolvePlays(): void {
        let plays = this.#plays;
        this.#plays = [];
        for (let play of plays) play.resolve();
    }

    #rejectPlays(reason: unknown): void {
        let plays = this.#plays;
        this.#plays = [];
        for (let play of plays) play.reject(reason);
    }

    /** Dispatch an event on the next tick (never from inside the call that caused it). */
    #queue(type: string): void {
        timers.setImmediate(() => this.dispatchEvent(new Event(type)));
    }

    get [Symbol.toStringTag](): string { return 'HTMLAudioElement'; }
}

for (let [name, value] of [['HAVE_NOTHING', 0], ['HAVE_METADATA', 1], ['HAVE_CURRENT_DATA', 2], ['HAVE_FUTURE_DATA', 3], ['HAVE_ENOUGH_DATA', 4]] as const) {
    Object.defineProperty(Audio.prototype, name, { value, enumerable: true });
}

defineEventHandlers(Audio.prototype, ['play', 'playing', 'pause', 'ended', 'error', 'timeupdate', 'volumechange',
    'loadstart', 'durationchange', 'loadedmetadata', 'loadeddata', 'canplay', 'canplaythrough', 'seeking', 'seeked']);
