// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Audio (M9): the web `Audio` (HTML media element API) as a global, the `audio` module (notes and sounds on every
// speaker, in sync) and `audio/dfpwm` (the speaker's codec). Hand-written; the speaker's own methods are the generated
// `SpeakerPeripheral`.
//
// Sound comes from DFPWM or mono 48 kHz PCM WAV data; a playing `Audio` streams it to the speakers in the background
// and keeps the program alive until it ends.

// --- Audio (HTML media element) ---

interface MediaError {
    /** `MEDIA_ERR_ABORTED` (1), `MEDIA_ERR_NETWORK` (2), `MEDIA_ERR_DECODE` (3) or `MEDIA_ERR_SRC_NOT_SUPPORTED` (4). */
    readonly code: number;
    readonly message: string;
    readonly MEDIA_ERR_ABORTED: 1;
    readonly MEDIA_ERR_NETWORK: 2;
    readonly MEDIA_ERR_DECODE: 3;
    readonly MEDIA_ERR_SRC_NOT_SUPPORTED: 4;
}
declare var MediaError: {
    new (code: number, message?: string): MediaError;
    prototype: MediaError;
    readonly MEDIA_ERR_ABORTED: 1;
    readonly MEDIA_ERR_NETWORK: 2;
    readonly MEDIA_ERR_DECODE: 3;
    readonly MEDIA_ERR_SRC_NOT_SUPPORTED: 4;
};

interface HTMLAudioElementEventMap {
    canplay: Event;
    canplaythrough: Event;
    durationchange: Event;
    ended: Event;
    error: Event;
    loadeddata: Event;
    loadedmetadata: Event;
    loadstart: Event;
    pause: Event;
    play: Event;
    playing: Event;
    seeked: Event;
    seeking: Event;
    timeupdate: Event;
    volumechange: Event;
}

/** Options of `new Audio(src, options)`. */
interface AudioInit {
    /** Which speakers play (ids, /dev paths or sides); default: every speaker of the computer. */
    speakers?: string | readonly string[];
}

/**
 * A sound played through the computer's speakers. All speakers of a play get the same audio at the same time. A playing
 * `Audio` keeps the program alive until it ends or is paused; when the program ends the speakers are stopped.
 */
interface HTMLAudioElement extends EventTarget {
    /** The path or URL; a relative path is resolved against the working directory when it is set. `""` for `srcObject`. */
    src: string;
    readonly currentSrc: string;
    /** The sound as bytes (DFPWM or WAV data) instead of a `src`. */
    srcObject: Uint8Array | ArrayBuffer | null;
    /** The speakers that play (ids); empty: every speaker. Takes effect with the next `play()`. */
    get speakers(): string[];
    set speakers(value: string | readonly string[]);
    readonly error: MediaError | null;
    /** 0 until the source is loaded, then 4. */
    readonly readyState: number;
    readonly paused: boolean;
    readonly ended: boolean;
    readonly seeking: boolean;
    /** Seconds; `NaN` until the source is loaded. */
    readonly duration: number;
    /** Seconds. Setting it while playing continues from there. */
    currentTime: number;
    loop: boolean;
    muted: boolean;
    /** 0 to 1: the speaker's volume (1 is normal). Applies to the next chunk, a second or two later. */
    volume: number;
    readonly playbackRate: 1;
    readonly defaultPlaybackRate: 1;
    /**
     * Start or continue playing. Resolves once the speakers have the first audio; rejects with `NotSupportedError` (no
     * source, a bad one, no speaker) or `AbortError` (`pause()` or a new source came first). At the end of the sound
     * it starts over.
     */
    play(): Promise<void>;
    /** Stop playing; `currentTime` stays. */
    pause(): void;
    /** Load the source again (stops playing, goes back to the start). */
    load(): void;
    onplay: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onplaying: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onpause: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onended: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onerror: ((this: HTMLAudioElement, ev: Event) => any) | null;
    ontimeupdate: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onvolumechange: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onloadstart: ((this: HTMLAudioElement, ev: Event) => any) | null;
    ondurationchange: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onloadedmetadata: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onloadeddata: ((this: HTMLAudioElement, ev: Event) => any) | null;
    oncanplay: ((this: HTMLAudioElement, ev: Event) => any) | null;
    oncanplaythrough: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onseeking: ((this: HTMLAudioElement, ev: Event) => any) | null;
    onseeked: ((this: HTMLAudioElement, ev: Event) => any) | null;
    readonly HAVE_NOTHING: 0;
    readonly HAVE_METADATA: 1;
    readonly HAVE_CURRENT_DATA: 2;
    readonly HAVE_FUTURE_DATA: 3;
    readonly HAVE_ENOUGH_DATA: 4;
    addEventListener<K extends keyof HTMLAudioElementEventMap>(type: K, listener: (this: HTMLAudioElement, ev: HTMLAudioElementEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
    addEventListener(type: string, listener: EventListenerOrEventListenerObject, options?: AddEventListenerOptions | boolean): void;
}
declare var Audio: {
    new (src?: string | URL | Uint8Array | ArrayBuffer, options?: AudioInit): HTMLAudioElement;
    prototype: HTMLAudioElement;
    readonly HAVE_NOTHING: 0;
    readonly HAVE_METADATA: 1;
    readonly HAVE_CURRENT_DATA: 2;
    readonly HAVE_FUTURE_DATA: 3;
    readonly HAVE_ENOUGH_DATA: 4;
};

// --- audio ---

/** The note block instruments of the speaker. */
type Instrument = "harp" | "basedrum" | "snare" | "hat" | "bass" | "flute" | "bell" | "guitar" | "chime"
    | "xylophone" | "iron_xylophone" | "cow_bell" | "didgeridoo" | "bit" | "banjo" | "pling";

/** Which speakers a call goes to. */
interface AudioTargetOptions {
    /** Speaker ids, /dev paths or sides; default: every speaker of the computer. */
    speakers?: string | readonly string[];
}

interface PlayNoteOptions extends AudioTargetOptions {
    /** In semitones, 0 to 24 (0, 12 and 24 are F#). Default 12. */
    pitch?: number;
    /** 0 to 3, default 1. */
    volume?: number;
}

interface PlaySoundOptions extends AudioTargetOptions {
    /** 0 to 3, default 1. */
    volume?: number;
    /** 0.5 to 2, default 1. */
    pitch?: number;
}

/**
 * The computer's speakers. `playNote` and `playSound` go to every selected speaker in the same tick (so several
 * speakers stay in sync) and return whether every speaker played: `false` if one had too many notes this tick or
 * already plays another sound. They throw if there is no speaker (`code: "ERR_NO_SPEAKER"`), the instrument is unknown
 * or the sound is a music disc (`code: "ERR_INVALID_ARG_VALUE"`).
 */
interface AudioModule {
    /** The global `Audio`. */
    readonly Audio: typeof Audio;
    readonly MediaError: typeof MediaError;
    /** The ids of the speakers `spec` names (default: all); throws if there is none, or one is no speaker. */
    speakers(spec?: string | readonly string[]): string[];
    playNote(instrument: Instrument | (string & {}), options?: PlayNoteOptions): boolean;
    playSound(name: string, options?: PlaySoundOptions): boolean;
    /** Stop everything the speakers play (also what an `Audio` streams: that one then goes silent). */
    stop(options?: AudioTargetOptions): void;
}

interface AudioModulePromises {
    speakers(spec?: string | readonly string[]): string[];
    playNote(instrument: Instrument | (string & {}), options?: PlayNoteOptions): Promise<boolean>;
    playSound(name: string, options?: PlaySoundOptions): Promise<boolean>;
    stop(options?: AudioTargetOptions): Promise<void>;
}

// --- audio/dfpwm ---

/** The codec of the speaker: DFPWM1a, 1 bit per sample at 48 kHz mono. PCM is an `Int8Array` of signed 8-bit samples. */
interface DfpwmEncoder {
    /** Encode the next samples of the stream; samples that do not fill a byte (8 samples) wait for the next call. */
    encode(samples: Int8Array): Uint8Array;
    /** End the stream: left-over samples are padded with silence into a last byte (empty if there are none). */
    flush(): Uint8Array;
}

interface DfpwmDecoder {
    /** Decode the next bytes of the stream: 8 samples per byte. */
    decode(data: Uint8Array): Int8Array;
}

interface DfpwmModule {
    /** Samples per second: 48000. */
    readonly SAMPLE_RATE: number;
    readonly Encoder: { new (): DfpwmEncoder; prototype: DfpwmEncoder };
    readonly Decoder: { new (): DfpwmDecoder; prototype: DfpwmDecoder };
    /** A whole sound at once; a final group of fewer than 8 samples is padded with silence. */
    encode(samples: Int8Array): Uint8Array;
    decode(data: Uint8Array): Int8Array;
}

declare function require(id: "audio"): AudioModule;
declare function require(id: "audio/promises"): AudioModulePromises;
declare function require(id: "audio/dfpwm"): DfpwmModule;
declare module "audio" { const audio: AudioModule; export = audio; }
declare module "audio/promises" { const audioPromises: AudioModulePromises; export = audioPromises; }
declare module "audio/dfpwm" { const dfpwm: DfpwmModule; export = dfpwm; }
