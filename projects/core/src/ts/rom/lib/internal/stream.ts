// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/stream.ts — streams over native pipes and files: what a program's stdin / stdout / stderr are when
// they are not a TTY (#68), and the listener machinery tty.ReadStream builds on.
//
//   const { readable, writable } = createPipe();   // a native pipe (internal/pty.createPipe), both ends as streams
//   writable.write('hi\n'); writable.end();
//   readable.on('data', (d) => …); readable.on('end', () => …);
//   new FileWriteStream('/var/log/x.log', { flags: 'a', maxSize: 16384 })   // appends, rotates to x.log.1
//
// Writes to a pipe have back-pressure, as in Node: above the pipe's capacity write() returns false and 'drain' follows
// once the reader caught up; synchronous code that writes to a full pipe waits (like a Linux pipe; a write larger
// than the pipe goes in pieces), async code cannot block and buffers on up to four times the capacity (beyond that
// the pipe drops the data: an 'error' ENOBUFS).
//
// isTTY is false on all of them. A PipeReadStream works like process.stdin on a TTY: listeners are registered
// natively in the calling thread on the `pipe_data` event the pipe pushes while the stream flows, so they may block
// and go away with their thread, and each holds a keep-alive handle while the stream flows. The pipe pushes the next
// event only once the listeners acknowledged the last one, so a slow or stopped reader lets the pipe fill up.

import events from 'internal/events';
import loop from 'internal/loop';
import pty from 'internal/pty';
import fs from 'fs';
import { decodeInput, hasSgrMouse, InputDecoder, SEQUENCE_TIMEOUT_MS } from '/rom/lib/internal/keys';
import * as timers from '/rom/lib/timers';
import { ERR_INVALID_ARG_TYPE, ERR_STREAM_WRITE_AFTER_END } from '/rom/lib/internal/errors';
import { validateFunction } from '/rom/lib/internal/validators';

export type Listener = (...args: any[]) => void;

/** Check a chunk: a string, or bytes (any `ArrayBufferView`), which a pipe takes as Latin-1. */
export function validateChunk(chunk: unknown): string | ArrayBufferView {
    if (typeof chunk === 'string' || ArrayBuffer.isView(chunk)) return chunk;
    throw new ERR_INVALID_ARG_TYPE('chunk', ['string', 'Uint8Array'], chunk);
}

/** Call a write callback asynchronously, as Node does. */
export function later(callback: unknown, error: Error | null = null): void {
    if (typeof callback === 'function') events.queueMicrotask(() => (callback as (err: Error | null) => void)(error));
}

/**
 * Node's cork() / uncork() for a write stream: while corked, writes are kept and their callbacks wait; the last
 * uncork() (or end()) sends them, consecutive text as one write. Corks nest.
 */
export class CorkedWrites {
    #count = 0;
    #chunks: (string | ArrayBufferView)[] = [];
    #callbacks: unknown[] = [];

    get count(): number { return this.#count; }

    cork(): void { this.#count++; }

    /** Keep a write while corked; false (nothing kept) when the stream is not corked. */
    hold(data: string | ArrayBufferView, callback: unknown): boolean {
        if (this.#count === 0) return false;
        this.#chunks.push(data);
        this.#callbacks.push(callback);
        return true;
    }

    /** One uncork(): true when it was the last one, and the kept writes must be flushed. */
    uncork(): boolean {
        if (this.#count === 0) return false;
        return --this.#count === 0;
    }

    /** Uncork completely and send the kept writes through `send`, then call their callbacks. */
    flush(send: (data: string | ArrayBufferView) => void): void {
        this.#count = 0;
        let chunks = this.#chunks, callbacks = this.#callbacks;
        this.#chunks = [];
        this.#callbacks = [];
        let text = '';
        for (let chunk of chunks) {
            if (typeof chunk === 'string') {
                text += chunk;
                continue;
            }
            if (text !== '') send(text);
            text = '';
            send(chunk);
        }
        if (text !== '') send(text);
        for (let callback of callbacks) later(callback);
    }
}

/**
 * Listeners of events other than the stream events (never emitted natively), so Node code adding e.g. 'error'
 * handlers keeps working.
 */
export class LocalListeners {
    #table: { [event: string]: Listener[] | undefined } = {};

    add(event: string, fn: Listener): void {
        (this.#table[event] ?? (this.#table[event] = [])).push(fn);
    }

    remove(event: string, fn: Listener): void {
        let list = this.#table[event];
        if (list === undefined) return;
        let index = list.lastIndexOf(fn);
        if (index < 0) index = list.findIndex((l) => (l as { listener?: Listener }).listener === fn);
        if (index >= 0) list.splice(index, 1);
    }

    clear(event?: string): void {
        if (event === undefined) this.#table = {}; else delete this.#table[event];
    }

    count(event: string): number {
        return (this.#table[event] ?? []).length;
    }

    emit(self: unknown, event: string, args: unknown[]): boolean {
        let list = this.#table[event];
        if (list === undefined || list.length === 0) return false;
        let snapshot = list.slice();
        for (let i = 0; i < snapshot.length; i++) snapshot[i].apply(self, args);
        return true;
    }

    once(event: string, fn: Listener): void {
        let wrapper = (...args: unknown[]) => {
            this.remove(event, wrapper);
            fn(...args);
        };
        (wrapper as { listener?: Listener }).listener = fn;
        this.add(event, wrapper);
    }
}

const STREAM_EVENTS: Record<string, true> = {
    data: true, keydown: true, keyup: true, mouse: true, paste: true, end: true,
};
/** The decoded input events: delivered one by one, in order, across listeners (see #deliverKeys). */
const KEY_EVENTS: Record<string, true> = { keydown: true, keyup: true, mouse: true, paste: true };

/** A listener added with stream.on(...) for a stream event. */
interface Subscription {
    event: string;
    fn: Listener;
    once: boolean;
    active: boolean;
    /** The owner tag when it was added (see ReadStreamOptions.owner). */
    owner: number;
    /** A custom event with a no-op listener, registered in the same thread: its listener count says whether the
     * thread is still alive (listeners of a stopped thread are discarded). */
    probe: string;
    noop: Listener;
    wrapper: (pipe: number, data: string | null | undefined) => void;
    /** A keep-alive handle owned by the subscribing thread: ref'd while the stream flows. */
    handle: number;
}

let nextSubscription = 1;

/** Options for a readable stream. */
export interface ReadStreamOptions {
    /** Who adds listeners now (the running job): removeAllListeners() only removes the current owner's. */
    owner?: () => number;
    /** Called when the stream starts (true) or stops (false) flowing. */
    onFlowing?: (flowing: boolean) => void;
    /**
     * Whether the listeners of `owner` get what is read now (default: everyone's do). A TTY's input goes to its
     * foreground process group only, so a stopped or background program does not take the shell's keys.
     */
    accept?: (owner: number) => boolean;
    /** The pipe to read (tty.ReadStream: default the TTY's stdin; a ChildProcess reads its child's stdout this way). */
    pipe?: PipeHandle;
}

/**
 * The readable end of a native pipe, as a Node-style stream: 'data' and 'end' events, pause/resume, plus readSync for
 * reading step by step. process.stdin is one when the program's input is a pipe or a file; tty.ReadStream adds what a
 * TTY has (raw mode, keyboard protocol).
 */
export class PipeReadStream {
    readonly fd: number = 0;
    readonly isTTY: boolean = false;
    readonly readable = true;
    #pipe: PipeHandle;
    #pipeId: number;
    #options: ReadStreamOptions;
    #flowing: boolean | null = null;
    #refd = true;
    #subscriptions: Subscription[] = [];
    #local = new LocalListeners();
    #closed = false;
    /** Per owner: the decoder of its keys, and the timer that ends the wait for the rest of a sequence. */
    #decoders = new Map<number, { decoder: InputDecoder; timer?: Timeout }>();

    constructor(pipe: PipeHandle, options: ReadStreamOptions = {}) {
        this.#pipe = pipe;
        this.#pipeId = pipe.getId();
        this.#options = options;
    }

    /** The native pipe. */
    get pipe(): PipeHandle { return this.#pipe; }
    /** Node's readableFlowing: null until someone reads, true while flowing, false once paused. */
    get readableFlowing(): boolean | null { return this.#flowing; }
    /** Whether the writing end closed the pipe (end of input once the buffered data is read). */
    get readableEnded(): boolean { return this.#pipe.isEnded() && this.#pipe.getBuffered() === 0; }

    /**
     * Whether the end of input ends the stream (a pipe: its listeners are dropped, so they no longer keep the program
     * alive, and 'close' follows 'end'). A TTY stays usable after Ctrl+D.
     */
    protected get endsAtEof(): boolean {
        return true;
    }

    /** Whether the terminal reports the mouse in pixels (only a TTY's input can). */
    isMousePixels(): boolean {
        return false;
    }

    /** What a 'data' listener or readSync gets for `data` the pipe delivered ('' to skip it). */
    protected decodeData(data: string): string {
        return data;
    }

    /** Set readableFlowing directly (used by job control to give a program a fresh stdin). */
    setFlowing(value: boolean | null): void {
        let was = this.#flowing === true;
        this.#flowing = value;
        this.#pipe.setFlowing(value === true);
        if (was !== (value === true) && this.#options.onFlowing) this.#options.onFlowing(value === true);
        this.#syncHandles();
    }

    pause(): this {
        if (this.#flowing !== false) {
            this.setFlowing(false);
            this.#local.emit(this, 'pause', []);
        }
        return this;
    }

    resume(): this {
        if (this.#flowing !== true) {
            this.setFlowing(true);
            this.#local.emit(this, 'resume', []);
        }
        return this;
    }

    isPaused(): boolean { return this.#flowing === false; }
    setEncoding(_encoding?: string): this { return this; }
    ref(): this { this.#refd = true; this.#syncHandles(); return this; }
    unref(): this { this.#refd = false; this.#syncHandles(); return this; }

    /**
     * CC extension: wait until input is available and return it (on a TTY in cooked mode a line, in raw mode what was
     * typed, as with 'data'), or `undefined` at end of input. For programs that read input step by step rather than
     * with listeners.
     */
    readSync(): string | undefined {
        while (true) {
            let data = this.#pipe.read();
            if (data === undefined) return undefined;
            data = this.decodeData(data);
            if (data !== '') return data;
        }
    }

    /** Like readSync, but on a TTY keys as the terminal reported them (kitty sequences included), for decoders. */
    readRawSync(): string | undefined {
        return this.#pipe.read();
    }

    /** @internal Like readRawSync, without waiting: '' when nothing came, `undefined` at end of input. */
    tryReadRawSync(): string | undefined {
        return this.#pipe.tryRead();
    }

    /**
     * @internal Whether a key's sequence may arrive in pieces, so that a decoder waits for its rest: anything but a
     * device's TTY, whose keys the terminal writes whole (a virtual TTY or a pipe gets what another program writes).
     */
    mayArriveSplit(): boolean {
        return true;
    }

    /** Drop what was written but not read yet. */
    discard(): void {
        while (true) {
            let data = this.#pipe.tryRead();
            if (data === undefined || data === '') return;
        }
    }

    /** Close the stream: nothing more is read, its listeners are removed (the pipe ends for the writer too). */
    destroy(): this {
        for (let sub of this.#subscriptions.slice()) this.#unsubscribe(sub);
        this.#pipe.end();
        this.#local.emit(this, 'close', []);
        return this;
    }

    /** Remove the stream listeners the current owner (the calling program) added, and emit 'close'. */
    protected closeForOwner(): void {
        this.removeListenersOf(this.#owner());
        this.#local.emit(this, 'close', []);
    }

    #owner(): number {
        return this.#options.owner ? this.#options.owner() : 0;
    }

    /** A program reading a stream stays alive while the stream flows (is not paused) and is ref'd. */
    #syncHandles(): void {
        let keep = this.#flowing !== false && this.#refd;
        for (let sub of this.#subscriptions) loop.handleRef(sub.handle, keep);
    }

    #unsubscribe(sub: Subscription): void {
        if (!sub.active) return;
        sub.active = false;
        events.off('pipe_data', sub.wrapper);
        events.off(sub.probe, sub.noop);
        loop.handleClose(sub.handle);
        let index = this.#subscriptions.indexOf(sub);
        if (index >= 0) this.#subscriptions.splice(index, 1);
        // It may have been the subscription to acknowledge a push it will no longer see.
        if (index >= 0 && index === this.#subscriptions.length) this.#pipe.acknowledge();
    }

    /** Forget subscriptions whose thread has been stopped. */
    #prune(): void {
        let alive: Subscription[] = [];
        for (let sub of this.#subscriptions) {
            if (sub.active && events.listenerCount(sub.probe) > 0) { alive.push(sub); continue; }
            sub.active = false;
            loop.handleClose(sub.handle);
        }
        this.#subscriptions = alive;
    }

    /** Deliver what the pipe pushed to one subscription, as its stream event (`null`: end of input). */
    #deliver(sub: Subscription, data: string | null | undefined): void {
        if (data == null && this.endsAtEof) {
            this.#unsubscribe(sub);
            if (sub.event === 'end') sub.fn.call(this);
            if (!this.#closed && !this.#subscriptions.some((other) => other.event === 'end')) {
                this.#closed = true;
                events.queueMicrotask(() => this.#local.emit(this, 'close', []));
            }
            return;
        }
        if (sub.event === 'end') {
            if (data != null) return;
            if (sub.once) this.#unsubscribe(sub);
            sub.fn.call(this);
        } else if (sub.event === 'data') {
            if (data == null) return;
            let text = this.decodeData(data);
            if (text === '') return; // only key releases
            if (sub.once) this.#unsubscribe(sub);
            sub.fn.call(this, text);
        } else if (data != null && this.#keyLead(sub.owner) === sub) {
            this.#deliverKeys(sub.owner, data);
        }
    }

    /** Whether the thread that added `sub` is still running (a stopped thread's listeners are discarded). */
    #alive(sub: Subscription): boolean {
        return sub.active && events.listenerCount(sub.probe) > 0;
    }

    /** Whether no subscription still alive comes after `sub` (or `sub` is gone): the last to see a push. */
    #lastAlive(sub: Subscription): boolean {
        let index = this.#subscriptions.indexOf(sub);
        if (index < 0) return true;
        for (let i = index + 1; i < this.#subscriptions.length; i++) if (this.#alive(this.#subscriptions[i]!)) return false;
        return true;
    }

    /** The key subscription of `owner` that delivers the keys to all of them (the oldest one still alive). */
    #keyLead(owner: number): Subscription | undefined {
        for (let sub of this.#subscriptions) {
            if (sub.owner === owner && KEY_EVENTS[sub.event] && this.#alive(sub)) return sub;
        }
        return undefined;
    }

    /**
     * Deliver the input in `data` to the 'keydown' / 'keyup' / 'mouse' / 'paste' listeners of `owner`, one by one, so
     * separate listeners see it in the order it came (each pipe_data listener would otherwise get the whole chunk in
     * turn). It is delivered from the thread of the oldest such listener.
     */
    #deliverKeys(owner: number, data: string): void {
        // Asked only when there is a report the answer matters for.
        let pixels = (text: string) => ({ mousePixels: hasSgrMouse(text) && this.isMousePixels() });
        if (!this.mayArriveSplit()) {
            this.#dispatchKeys(owner, decodeInput(data, pixels(data)));
            return;
        }
        const state = this.#decoders.get(owner) ?? { decoder: new InputDecoder() };
        this.#decoders.set(owner, state);
        if (state.timer !== undefined) timers.clearTimeout(state.timer);
        state.timer = undefined;
        let decoder = state.decoder;
        this.#dispatchKeys(owner, decoder.feed(data, pixels(decoder.pending + data)));
        if (decoder.timesOut) {
            state.timer = timers.setTimeout(() => {
                state.timer = undefined;
                this.#dispatchKeys(owner, decoder.flush(pixels(decoder.pending)));
            }, SEQUENCE_TIMEOUT_MS);
            state.timer.unref();
        }
    }

    #dispatchKeys(owner: number, inputs: TtyInput[]): void {
        for (let input of inputs) {
            for (let sub of this.#subscriptions.slice()) {
                if (sub.owner !== owner || sub.event !== input.type || !this.#alive(sub)) continue;
                if (sub.once) this.#unsubscribe(sub);
                sub.fn.call(this, input);
            }
        }
    }

    #subscribe(event: string, fn: Listener, once: boolean): void {
        validateFunction(fn, 'listener');
        this.#prune();
        let sub: Subscription = {
            event, fn, once, active: true, owner: this.#owner(),
            probe: 'stream:read:' + nextSubscription++,
            noop: () => { /* liveness probe */ },
            wrapper: (pipe: number, data: string | null | undefined) => {
                if (pipe !== this.#pipeId) return;
                try {
                    if (!sub.active) return;
                    let accept = this.#options.accept;
                    if (accept !== undefined && !accept(sub.owner)) return;
                    this.#deliver(sub, data);
                } finally {
                    // Handled by every subscription (the last one runs last): the pipe may push the next one. Not
                    // before: a reader that pauses while it handles this (bash's readline taking a command line)
                    // leaves what was typed since in the pipe, for the program it starts. A reader that is busy or
                    // stopped receives none, so the pipe fills up and holds back its writer.
                    if (this.#lastAlive(sub)) this.#pipe.acknowledge();
                }
            },
            handle: loop.handle(),
        };
        events.on('pipe_data', sub.wrapper);
        events.on(sub.probe, sub.noop);
        this.#subscriptions.push(sub);
        // A push that reached nobody (its reader was killed meanwhile) is never acknowledged: let the new reader go on.
        this.#pipe.acknowledge();
        // Like Node: adding a 'data' listener starts the flow, unless the stream was paused explicitly (so do the
        // browser-like 'keydown' / 'keyup' and 'mouse').
        if ((event === 'data' || event === 'keydown' || event === 'keyup' || event === 'mouse') && this.#flowing === null) {
            this.resume();
        }
        this.#syncHandles();
    }

    /** Remove the stream listeners added by `owner` (job control: what a program left behind). */
    removeListenersOf(owner: number): void {
        for (let sub of this.#subscriptions.slice()) if (sub.owner === owner) this.#unsubscribe(sub);
        let state = this.#decoders.get(owner);
        if (state?.timer !== undefined) timers.clearTimeout(state.timer);
        this.#decoders.delete(owner);
    }

    on(event: string, listener: Listener): this {
        if (STREAM_EVENTS[event]) this.#subscribe(event, listener, false); else this.#local.add(event, listener);
        return this;
    }

    addListener(event: string, listener: Listener): this { return this.on(event, listener); }

    once(event: string, listener: Listener): this {
        if (STREAM_EVENTS[event]) this.#subscribe(event, listener, true); else this.#local.once(event, listener);
        return this;
    }

    off(event: string, listener: Listener): this {
        if (!STREAM_EVENTS[event]) { this.#local.remove(event, listener); return this; }
        for (let i = this.#subscriptions.length - 1; i >= 0; i--) {
            let sub = this.#subscriptions[i];
            if (sub.event === event && sub.fn === listener) { this.#unsubscribe(sub); break; }
        }
        return this;
    }

    removeListener(event: string, listener: Listener): this { return this.off(event, listener); }

    /** Removes the listeners added by the current owner (a program cannot remove the shell's). */
    removeAllListeners(event?: string): this {
        let owner = this.#owner();
        for (let sub of this.#subscriptions.slice()) {
            if (sub.owner === owner && (event === undefined || sub.event === event)) this.#unsubscribe(sub);
        }
        this.#local.clear(event);
        return this;
    }

    emit(event: string, ...args: unknown[]): boolean {
        if (!STREAM_EVENTS[event]) return this.#local.emit(this, event, args);
        // Deliver directly to the listeners (from the calling thread, so they cannot block here).
        this.#prune();
        let any = false;
        for (let sub of this.#subscriptions.slice()) {
            if (sub.event !== event || !sub.active) continue;
            any = true;
            if (sub.once) this.#unsubscribe(sub);
            sub.fn.apply(this, args);
        }
        return any;
    }

    listenerCount(event: string): number {
        if (!STREAM_EVENTS[event]) return this.#local.count(event);
        this.#prune();
        let count = 0;
        for (let sub of this.#subscriptions) if (sub.event === event) count++;
        return count;
    }
}

/** Whether `error` is the engine's refusal to block inside async code (a promise job, a generator). */
function isBlockingRefused(error: unknown): boolean {
    return /cannot be used inside async code/.test(String((error as Error | undefined)?.message ?? ''));
}

/** Characters (or bytes) `from` up to `to` of a chunk. */
function slice(data: string | ArrayBufferView, from: number, to: number): string | ArrayBufferView {
    if (typeof data === 'string') return data.slice(from, to);
    return new Uint8Array(data.buffer, data.byteOffset + from, to - from);
}

/** An error with a system-style code (ENOBUFS, …). */
function codeError(code: string, message: string): Error {
    let error = new Error(`${code}: ${message}`);
    (error as Error & { code: string }).code = code;
    return error;
}

/**
 * Shared by the writable streams: Node's write/end bookkeeping, back-pressure ('drain') and local listeners ('finish',
 * 'close', 'error', 'drain').
 */
abstract class WritableBase {
    readonly fd: number;
    readonly isTTY: boolean = false;
    #local = new LocalListeners();
    #ended = false;
    #corked = new CorkedWrites();

    constructor(fd: number) {
        this.fd = fd;
    }

    get writable(): boolean { return !this.#ended; }
    get writableEnded(): boolean { return this.#ended; }
    get writableCorked(): number { return this.#corked.count; }

    /** Keep the following writes until uncork() (as many as cork() calls), then send them as one. */
    cork(): void { this.#corked.cork(); }

    uncork(): void {
        if (this.#corked.uncork()) this.#corked.flush((data) => this.writeChunk(data));
    }

    /** Write the validated chunk. */
    protected abstract writeChunk(data: string | ArrayBufferView): void;

    /** Whether writes should be held back now; if so, 'drain' must be emitted once they may go on. */
    protected needsDrain(): boolean {
        return false;
    }

    /** Report a failed write: as an 'error' event if anyone listens, else it is dropped (it must not kill a service). */
    protected failed(error: Error): void {
        events.queueMicrotask(() => {
            if (this.#local.count('error') > 0) this.#local.emit(this, 'error', [error]);
        });
    }

    /** The stream ended: release what it holds. */
    protected abstract endStream(): void;

    write(chunk: string | Uint8Array, encoding?: string | ((err: Error | null) => void), callback?: (err: Error | null) => void): boolean {
        if (typeof encoding === 'function') callback = encoding;
        let data = validateChunk(chunk);
        if (this.#ended) {
            let error = new ERR_STREAM_WRITE_AFTER_END();
            later(callback, error);
            events.queueMicrotask(() => this.#local.emit(this, 'error', [error]));
            return false;
        }
        if (this.#corked.hold(data, callback)) return !this.needsDrain();
        this.writeChunk(data);
        later(callback);
        return !this.needsDrain();
    }

    end(chunk?: string | Uint8Array | (() => void), encoding?: string | (() => void), callback?: () => void): this {
        if (typeof chunk === 'function') { callback = chunk; chunk = undefined; }
        if (typeof encoding === 'function') callback = encoding;
        if (this.#ended) {
            later(callback);
            return this;
        }
        if (chunk !== undefined) this.write(chunk);
        this.#corked.flush((data) => this.writeChunk(data));
        this.#ended = true;
        this.endStream();
        events.queueMicrotask(() => {
            this.#local.emit(this, 'finish', []);
            this.#local.emit(this, 'close', []);
            if (typeof callback === 'function') callback();
        });
        return this;
    }

    destroy(): this {
        return this.end();
    }

    on(event: string, listener: Listener): this { this.#local.add(event, listener); return this; }
    addListener(event: string, listener: Listener): this { return this.on(event, listener); }
    once(event: string, listener: Listener): this { this.#local.once(event, listener); return this; }
    off(event: string, listener: Listener): this { this.#local.remove(event, listener); return this; }
    removeListener(event: string, listener: Listener): this { return this.off(event, listener); }
    removeAllListeners(event?: string): this { this.#local.clear(event); return this; }
    emit(event: string, ...args: unknown[]): boolean { return this.#local.emit(this, event, args); }
    listenerCount(event: string): number { return this.#local.count(event); }
}

/** The writable end of a native pipe: what is written is read at the other end; end() closes the pipe. */
export class PipeWriteStream extends WritableBase {
    #pipe: PipeHandle;

    constructor(pipe: PipeHandle, fd = 1) {
        super(fd);
        this.#pipe = pipe;
    }

    /** The native pipe. */
    get pipe(): PipeHandle { return this.#pipe; }

    /**
     * Called when a write finds the pipe closed by its reader (a shell sends the writer SIGPIPE, so `yes | head`
     * ends); without it such writes are dropped.
     */
    onBrokenPipe: (() => void) | undefined = undefined;

    #drainArmed = false;
    #endedHere = false;
    #capacity = 0;

    protected writeChunk(data: string | ArrayBufferView): void {
        // Code that may block writes more than the pipe holds in pieces of its capacity, waiting before each, so the
        // pipe never has to take more than its limit at once. Async code cannot wait: the rest goes at once.
        let capacity = this.#capacity || (this.#capacity = this.#pipe.getCapacity());
        let length = typeof data === 'string' ? data.length : data.byteLength;
        for (let from = 0; from < length; from += capacity) {
            if (this.#pipe.isFull() && !this.#waitDrain()) {
                this.#writeOrFail(slice(data, from, length));
                return;
            }
            if (!this.#writeOrFail(slice(data, from, Math.min(from + capacity, length)))) return;
        }
        if (length === 0) this.#writeOrFail(data);
    }

    /** Wait until the pipe has room; false in async code, where nothing may block. */
    #waitDrain(): boolean {
        try {
            this.#pipe.waitDrain();
            return true;
        } catch (error: unknown) {
            // A reader that went away while we waited is a broken pipe (the write reports it), not an error here.
            if (!isBlockingRefused(error) && !this.#pipe.isEnded()) throw error;
            return !isBlockingRefused(error);
        }
    }

    #writeOrFail(data: string | ArrayBufferView): boolean {
        if (this.#pipe.write(data)) return true;
        if (!this.#pipe.isEnded()) {
            this.failed(codeError('ENOBUFS',
                'the pipe holds four times its capacity and its reader does not read: write in pieces and wait for '
                + "'drain' once write() returns false"));
        } else if (!this.#endedHere && this.onBrokenPipe !== undefined) {
            this.onBrokenPipe();
        }
        return false;
    }

    protected override needsDrain(): boolean {
        if (!this.#pipe.isFull()) return false;
        if (!this.#drainArmed && this.#pipe.notifyDrain()) {
            this.#drainArmed = true;
            let id = this.#pipe.getId();
            let onDrain = (pipe: number) => {
                if (pipe !== id) return;
                events.off('pipe_drain', onDrain);
                this.#drainArmed = false;
                this.emit('drain');
            };
            events.on('pipe_drain', onDrain);
        }
        return true;
    }

    protected endStream(): void {
        this.#endedHere = true;
        this.#pipe.end();
    }
}

/** A writable stream that drops what is written (stdout 'ignore'). */
export class NullWriteStream extends WritableBase {
    protected writeChunk(_data: string | ArrayBufferView): void {
        // Discarded.
    }

    protected endStream(): void {
        // Nothing to release.
    }
}

export interface FileWriteStreamOptions {
    /** 'a' (the default) appends, 'w' truncates the file first. */
    flags?: 'a' | 'w';
    /**
     * Rotate the file when it grows beyond this many bytes: it becomes `<path>.1` (replacing an older one) and a new
     * file is started. Default: no limit.
     */
    maxSize?: number;
}

/** UTF-8 length of `data` (bytes as they are). */
function byteLength(data: string | ArrayBufferView): number {
    if (typeof data !== 'string') return data.byteLength;
    let n = 0;
    for (let i = 0; i < data.length; i++) {
        let c = data.charCodeAt(i);
        n += c < 0x80 ? 1 : c < 0x800 ? 2 : c >= 0xd800 && c < 0xdc00 ? (i++, 4) : 3;
    }
    return n;
}

/** A file as a writable stream (`>`, `>>`, a service's log): each write goes to the file at once. */
export class FileWriteStream extends WritableBase {
    readonly path: string;
    /** The size it rotates at (undefined: none). */
    readonly maxSize: number | undefined;
    #maxSize: number;
    #size = 0;

    constructor(path: string, options: FileWriteStreamOptions = {}, fd = 1) {
        super(fd);
        this.path = path;
        this.#maxSize = options.maxSize ?? Infinity;
        this.maxSize = options.maxSize;
        if (options.flags === 'w' || !fs.existsSync(path)) {
            fs.writeFileSync(path, '');
        } else {
            this.#size = fs.statSync(path).size;
        }
    }

    protected writeChunk(data: string | ArrayBufferView): void {
        let length = byteLength(data);
        // A single chunk larger than the limit: only its end is kept.
        while (length > this.#maxSize) {
            data = typeof data === 'string'
                ? data.slice(Math.max(1, data.length - this.#maxSize))
                : new Uint8Array(data.buffer, data.byteOffset + data.byteLength - this.#maxSize, this.#maxSize);
            length = byteLength(data);
        }
        try {
            if (this.#size > 0 && this.#size + length > this.#maxSize) {
                fs.rmSync(this.path + '.1', { force: true });
                fs.renameSync(this.path, this.path + '.1');
                fs.writeFileSync(this.path, '');
                this.#size = 0;
            }
            fs.appendFileSync(this.path, data as string | Uint8Array);
            this.#size += length;
        } catch (error: unknown) {
            // A full or read-only disk: the write is lost, the writer (a service's console.log) goes on.
            this.failed(error as Error);
        }
    }

    protected endStream(): void {
        // Nothing is held open between writes.
    }
}

/** A native pipe and both of its ends as streams. */
export function createPipe(options: ReadStreamOptions = {}, fd = 1): { readable: PipeReadStream; writable: PipeWriteStream } {
    let pipe = pty.createPipe();
    return { readable: new PipeReadStream(pipe, options), writable: new PipeWriteStream(pipe, fd) };
}

/** A readable stream at end of input (stdin 'ignore', a service's stdin). */
export function emptyInput(options: ReadStreamOptions = {}): PipeReadStream {
    let pipe = pty.createPipe();
    pipe.end();
    return new PipeReadStream(pipe, options);
}

/** A writable stream that drops what is written (stdout 'ignore'). */
export function discardOutput(fd = 1): NullWriteStream {
    return new NullWriteStream(fd);
}

/** A file's text as a readable stream (`< file`): read at once, then end of input. */
export function fileInput(path: string, options: ReadStreamOptions = {}): PipeReadStream {
    let text = fs.readFileSync(path, 'utf8') as string;
    // Big enough for the whole file, which is in memory anyway.
    let pipe = pty.createPipe(text.length);
    pipe.write(text);
    pipe.end();
    return new PipeReadStream(pipe, options);
}
