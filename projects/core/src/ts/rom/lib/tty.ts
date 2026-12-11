// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/tty.ts — Node's `tty` module for CC TTYs.
//
// A TTY is native: a pair of pipes plus a line discipline (cooked mode with echo and line editing, or raw mode). A TTY
// is shown by a device (a console of the computer's screen, a monitor), whose terminal emulator renders its output, or
// it is virtual: whoever holds it reads what programs write and types for them.
//
//   const t = new TTY(20, 5);                  // a virtual TTY
//   t.stdout.write('hi');                       // what a program on it writes …
//   t.readOutput();                             // … is read by whoever holds it ('hi')
//   const mon = TTY.from(monitor.getTty());     // the TTY of a monitor
//
// ReadStream / WriteStream are the Node stream classes (process.stdin / process.stdout are instances): 'data' and 'end'
// events (plus 'keydown' / 'keyup'), pause/resume, setRawMode; write, cursorTo/moveCursor/clearLine, columns/rows.
//
// Listeners added with stream.on(...) are registered *natively* in the calling thread, on the `pipe_data` event the
// TTY pushes while the stream flows. So they belong to the thread that adds them: they may block, and they are
// discarded when that thread is stopped. Each listener holds a keep-alive handle while the stream flows, so a program
// reading a TTY stays alive (as in Node).

import events from 'internal/events';
import pty from 'internal/pty';
import { Color } from '/rom/lib/color';
import { CSI } from '/rom/lib/internal/csi';
import { toLegacy } from '/rom/lib/internal/keys';
import { validateInteger, validateOneOf } from '/rom/lib/internal/validators';
import { CorkedWrites, LocalListeners, PipeReadStream, later, validateChunk, type Listener, type ReadStreamOptions } from '/rom/lib/internal/stream';

export type { ReadStreamOptions } from '/rom/lib/internal/stream';

/**
 * The other direction of CSI: decodeInput(data) splits what a TTY delivers into keyboard events (`keydown` / `keyup`,
 * like the browser's: `key`, `code`, `repeat`, `ctrlKey` …) and mouse events, compared against InputType / Key /
 * MouseAction / MouseButton instead of strings.
 */
export { decodeInput, InputType, Key, MouseAction, MouseButton } from '/rom/lib/internal/keys';

/**
 * The escape sequences a TTY understands, so programs (and the ROM) need not spell them out: cursor movement as
 * readline and Node's tty.WriteStream write it, plus showing the cursor, clearing, colours, blit and mouse reports.
 */
export { CSI };

/** The flags of the kitty keyboard protocol, for CSI.pushKeyboardFlags (combined with `|`). */
export const KeyboardFlag = Object.freeze({
    /** Escape codes for keys that are ambiguous otherwise: Esc, Alt/Ctrl+key, the keypad. */
    DISAMBIGUATE: 1,
    /** Report repeats and releases. */
    REPORT_EVENT_TYPES: 2,
    /** Report the shifted key too. */
    REPORT_ALTERNATE_KEYS: 4,
    /** Every key as an escape code, also text keys, Enter, Tab, Backspace and modifier keys. */
    REPORT_ALL_KEYS: 8,
    /** With REPORT_ALL_KEYS: the text a key types, as part of its escape code. */
    REPORT_TEXT: 16,
} as const);

/**
 * What a stream in raw mode asks a terminal with a keyboard for (the 'kitty' protocol): every key, with its events and
 * text.
 */
const KITTY_FLAGS = KeyboardFlag.DISAMBIGUATE | KeyboardFlag.REPORT_EVENT_TYPES | KeyboardFlag.REPORT_ALL_KEYS
    | KeyboardFlag.REPORT_TEXT;

/** The stream event fired when the TTY changes its size (native `tty_resize`). */
const RESIZE = 'resize';

interface ResizeListener {
    fn: Listener;
    native: (tty: number) => void;
}

const BEL_BYTE = CSI.bell.charCodeAt(0);
/** Bytes decoded per String.fromCharCode.apply call (stays below the apply argument limit). */
const DECODE_SLICE = 4096;

/**
 * Whether written text rings the terminal bell: a BEL (`\x07`) outside an OSC sequence (`ESC ] … BEL` ends one). The
 * emulator ignores BEL; the OS plays it on a speaker (`tty_bell`).
 */
function hasBell(chunk: string | ArrayBufferView): boolean {
    let data: string;
    if (typeof chunk === 'string') {
        data = chunk;
    } else {
        let bytes = new Uint8Array(chunk.buffer, chunk.byteOffset, chunk.byteLength);
        if (bytes.indexOf(BEL_BYTE) < 0) return false;
        // Rare (the output has a BEL): decode to look for OSC sequences.
        data = '';
        for (let i = 0; i < bytes.length; i += DECODE_SLICE) {
            data += String.fromCharCode.apply(null, bytes.subarray(i, i + DECODE_SLICE) as unknown as number[]);
        }
    }
    if (data.indexOf(CSI.bell) < 0) return false;
    return data.replace(/\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)/g, '').indexOf(CSI.bell) >= 0;
}

/**
 * Node's tty.WriteStream: what programs write to a TTY (`stdout` or `stderr`). A BEL in the output emits the bus event
 * `tty_bell` (once per write; corked writes are one), which the OS turns into a sound.
 */
export class WriteStream implements TtyWriteStream {
    readonly fd: number;
    readonly isTTY: true = true;
    readonly writable = true;
    #tty: TtyHandle;
    #pipe: PipeHandle;
    #local = new LocalListeners();
    #resize: ResizeListener[] = [];
    #corked = new CorkedWrites();

    constructor(tty: TtyHandle, pipe: PipeHandle, fd: number) {
        this.#tty = tty;
        this.#pipe = pipe;
        this.fd = fd;
    }

    get columns(): number { return this.#tty.getSize().columns; }
    get rows(): number { return this.#tty.getSize().rows; }

    /** @internal The native TTY (a child process on GraalJS gets it handed over). */
    get nativeTty(): TtyHandle { return this.#tty; }

    write(chunk: string | Uint8Array, encoding?: string | ((err: Error | null) => void), callback?: (err: Error | null) => void): boolean {
        if (typeof encoding === 'function') { callback = encoding; encoding = undefined; }
        let data = validateChunk(chunk);
        if (this.#corked.hold(data, callback)) return true;
        this.#send(data);
        later(callback);
        return true;
    }

    #send(data: string | ArrayBufferView): void {
        this.#pipe.write(data);
        if (hasBell(data)) events.emit('tty_bell', this.#tty.getId());
    }

    /** How many cork() calls are not undone by uncork() yet. */
    get writableCorked(): number { return this.#corked.count; }

    /**
     * Keep the following writes until uncork(), then send them as one: a frame drawn in many writes reaches the
     * terminal at once. Corks nest (as many uncork() calls as cork() calls); there is no flush on its own.
     */
    cork(): void { this.#corked.cork(); }

    uncork(): void {
        if (this.#corked.uncork()) this.#corked.flush((data) => this.#send(data));
    }

    cursorTo(x: number, y?: number | (() => void), callback?: () => void): boolean {
        if (typeof y === 'function') { callback = y; y = undefined; }
        return this.write(CSI.cursorTo(x, y), callback);
    }

    moveCursor(dx: number, dy: number, callback?: () => void): boolean {
        let data = CSI.moveCursor(dx, dy);
        if (data === '') { later(callback); return true; }
        return this.write(data, callback);
    }

    clearLine(dir: number, callback?: () => void): boolean { return this.write(CSI.clearLine(dir), callback); }
    clearScreenDown(callback?: () => void): boolean { return this.write(CSI.clearScreenDown, callback); }

    getWindowSize(): [number, number] {
        let size = this.#tty.getSize();
        return [size.columns, size.rows];
    }

    hasColors(count?: number | object): boolean {
        let n = typeof count === 'number' ? count : 16;
        return n <= (this.#tty.isColor() ? 16 : 2);
    }

    getColorDepth(): number { return this.#tty.isColor() ? 4 : 1; }

    /**
     * CC extension: the color index `index` (0–15) shows on the device (set with CSI.setPaletteColor, else the
     * default), or undefined for a virtual TTY.
     */
    getPaletteColor(index: number): Color | undefined {
        validateInteger(index, 'index', 0, 15);
        let rgb = this.#tty.getPaletteColor(index);
        return rgb === undefined ? undefined : Color.from(rgb);
    }

    /** CC extension: whether the device showing this TTY has a display to draw on directly (openFramebuffer()). */
    hasFramebuffer(): boolean { return this.#tty.hasFramebuffer(); }

    /** CC extension: take the display of the device showing this TTY for direct drawing (#91). */
    openFramebuffer(): Framebuffer { return this.#tty.openFramebuffer(); }

    on(event: string, listener: Listener): this {
        if (event === RESIZE) this.#addResize(listener, false); else this.#local.add(event, listener);
        return this;
    }

    /** 'resize' listeners are native `tty_resize` listeners of the calling thread, filtered to this TTY. */
    #addResize(listener: Listener, once: boolean): void {
        let id = this.#tty.getId();
        let entry: ResizeListener = {
            fn: listener,
            native: (tty: number) => {
                if (tty !== id) return;
                if (once) this.#removeResize(entry);
                listener.call(this);
            },
        };
        this.#resize.push(entry);
        events.on('tty_resize', entry.native);
    }

    #removeResize(entry: ResizeListener): void {
        let index = this.#resize.indexOf(entry);
        if (index >= 0) this.#resize.splice(index, 1);
        events.off('tty_resize', entry.native);
    }

    addListener(event: string, listener: Listener): this { return this.on(event, listener); }

    once(event: string, listener: Listener): this {
        if (event === RESIZE) { this.#addResize(listener, true); return this; }
        let local = this.#local;
        let wrapper = function (this: unknown, ...args: unknown[]) {
            local.remove(event, wrapper);
            listener.apply(this, args);
        };
        local.add(event, wrapper);
        return this;
    }

    off(event: string, listener: Listener): this {
        if (event !== RESIZE) { this.#local.remove(event, listener); return this; }
        for (let i = this.#resize.length - 1; i >= 0; i--) {
            if (this.#resize[i].fn === listener) { this.#removeResize(this.#resize[i]); break; }
        }
        return this;
    }

    removeListener(event: string, listener: Listener): this { return this.off(event, listener); }

    removeAllListeners(event?: string): this {
        this.#local.clear(event);
        if (event === undefined || event === RESIZE) {
            for (let entry of this.#resize.slice()) this.#removeResize(entry);
        }
        return this;
    }

    emit(event: string, ...args: unknown[]): boolean {
        if (event !== RESIZE) return this.#local.emit(this, event, args);
        let snapshot = this.#resize.slice();
        for (let entry of snapshot) entry.fn.apply(this, args);
        return snapshot.length > 0;
    }

    listenerCount(event: string): number {
        return event === RESIZE ? this.#resize.length : this.#local.count(event);
    }
}

/**
 * How a terminal reports keys in raw mode: 'kitty' (the default) reports every key with its presses, repeats and
 * releases; 'legacy' only sends what a key types (as terminals traditionally do).
 */
export type KeyboardProtocol = 'kitty' | 'legacy';

/**
 * Node's tty.ReadStream: what programs read from a TTY (`stdin`). The stream machinery (listeners in the calling
 * thread, flowing, readSync) is PipeReadStream's; a TTY adds raw mode and the keyboard protocol, and delivers keys
 * to 'data' listeners as a terminal traditionally sends them.
 */
export class ReadStream extends PipeReadStream {
    override readonly isTTY: true = true;

    // A terminal stays usable after Ctrl+D (end of input).
    protected override get endsAtEof(): boolean {
        return false;
    }

    #tty: TtyHandle;
    #ownPipe: boolean;
    #protocol: KeyboardProtocol = 'kitty';
    /** Whether this stream asked the terminal for the kitty keyboard protocol. */
    #keyboardPushed = false;

    constructor(tty: TtyHandle, options: ReadStreamOptions = {}) {
        super(options.pipe ?? tty.getStdin(), options);
        this.#tty = tty;
        this.#ownPipe = options.pipe === undefined;
    }

    /**
     * A terminal's input is shared by every program on it (and outlives them): destroy() only drops the calling
     * program's listeners, it never ends the TTY's input pipe.
     */
    override destroy(): this {
        this.closeForOwner();
        return this;
    }

    get isRaw(): boolean { return this.#tty.isRaw(); }

    /** @internal The native TTY whose input this reads, or null when it reads another pipe. */
    get nativeTty(): TtyHandle | null { return this.#ownPipe ? this.#tty : null; }

    protected override decodeData(data: string): string {
        return toLegacy(data);
    }

    override isMousePixels(): boolean {
        return this.#tty.isMousePixels();
    }

    /** @internal A device's TTY (a console, a monitor) gets every key whole; a virtual TTY what a program writes. */
    override mayArriveSplit(): boolean {
        return !this.#ownPipe || this.#tty.isResizable();
    }

    setRawMode(mode: boolean): this {
        this.#tty.setRaw(!!mode);
        this.#syncKeyboard();
        return this;
    }

    /**
     * CC extension: how the terminal reports keys in raw mode. 'kitty' (the default) reports every key with its
     * releases and repeats (so there are 'keyup' events), 'legacy' only key presses. Either way 'data' and readSync
     * look the same (keys as a terminal traditionally sends them).
     */
    setKeyboardProtocol(protocol: KeyboardProtocol): this {
        validateOneOf(protocol, 'protocol', ['kitty', 'legacy']);
        this.#protocol = protocol;
        this.#syncKeyboard();
        return this;
    }

    getKeyboardProtocol(): KeyboardProtocol { return this.#protocol; }

    /**
     * In raw mode with the 'kitty' protocol, ask the terminal for it, and undo that otherwise (the terminal keeps a
     * stack of these requests). Only for a TTY shown on a device (which may have a keyboard), not a virtual one or a
     * child's output.
     */
    #syncKeyboard(): void {
        if (!this.#ownPipe || this.#tty.getCursorColumn() === undefined) return;
        let want = this.#tty.isRaw() && this.#protocol === 'kitty';
        if (want === this.#keyboardPushed) return;
        this.#keyboardPushed = want;
        this.#tty.getStdout().write(want ? CSI.pushKeyboardFlags(KITTY_FLAGS) : CSI.popKeyboardFlags());
    }
}

/** The native TTY TTY.from() hands to the constructor. */
let wrapping: TtyHandle | undefined;

/**
 * A TTY: `stdin` (what programs read; input() types into it), `stdout` / `stderr` (what programs write; for a virtual
 * TTY, readOutput() / readErrorOutput() read it).
 */
export class TTY {
    readonly stdin: ReadStream;
    readonly stdout: WriteStream;
    readonly stderr: WriteStream;
    /** The native TTY. */
    readonly handle: TtyHandle;

    /**
     * A virtual TTY (not shown anywhere): `new TTY(columns?, rows?)` (default 51 × 19). To wrap the TTY of a device
     * (a console, a monitor), use TTY.from(handle).
     */
    constructor(columns?: number, rows?: number, options?: ReadStreamOptions) {
        this.handle = wrapping ?? pty.create(columns, rows);
        wrapping = undefined;
        // A device shows the cursor while its stdin is read (a virtual TTY's output gets no cursor sequences).
        let onFlowing = options?.onFlowing;
        if (onFlowing === undefined && this.handle.getCursorColumn() !== undefined) {
            let shown = false;
            onFlowing = (flowing: boolean) => {
                if (flowing === shown) return;
                shown = flowing;
                this.stdout.write(flowing ? CSI.showCursor : CSI.hideCursor);
            };
        }
        this.stdin = new ReadStream(this.handle, { ...options, onFlowing });
        this.stdout = new WriteStream(this.handle, this.handle.getStdout(), 1);
        this.stderr = new WriteStream(this.handle, this.handle.getStderr(), 2);
    }

    /** Wrap a native TTY (`monitor.getTty()`, `require('screen').getConsole(n)`). */
    static from(handle: TtyHandle, options?: ReadStreamOptions): TTY {
        wrapping = handle;
        return new TTY(undefined, undefined, options);
    }

    get columns(): number { return this.handle.getSize().columns; }
    get rows(): number { return this.handle.getSize().rows; }
    get isRaw(): boolean { return this.handle.isRaw(); }

    setRawMode(mode: boolean): this {
        this.stdin.setRawMode(mode);
        return this;
    }

    isColor(): boolean { return this.handle.isColor(); }

    /** Resize a virtual TTY. */
    setSize(columns: number, rows: number): void { this.handle.setSize(columns, rows); }

    /** What programs write to `stdout` (a virtual TTY): blocks until there is some; `undefined` once it ended. */
    readOutput(): string | undefined { return this.handle.getStdout().read(); }

    /** What programs write to `stderr` (a virtual TTY). */
    readErrorOutput(): string | undefined { return this.handle.getStderr().read(); }

    /** Type into the TTY: the text passes its line discipline, as if typed. */
    input(text: string | ArrayBufferView): void { this.handle.getStdin().write(text); }

    /** The cursor column of the device showing this TTY (0 at the start of a line), or undefined for a virtual one. */
    cursorColumn(): number | undefined { return this.handle.getCursorColumn(); }

    /** Whether the device showing this TTY has a display to draw on directly (a screen console, a monitor). */
    hasFramebuffer(): boolean { return this.handle.hasFramebuffer(); }

    /** Take the display of the device showing this TTY for direct drawing (#91); see Framebuffer. */
    openFramebuffer(): Framebuffer { return this.handle.openFramebuffer(); }
}

/**
 * Whether `fd` is a TTY: process.stdin, process.stdout or process.stderr (0, 1, 2) of the calling program, when it is
 * one (not a pipe or a file).
 */
export function isatty(fd: number): boolean {
    if (fd !== 0 && fd !== 1 && fd !== 2) return false;
    let job = (require('/rom/lib/internal/tty') as typeof import('/rom/lib/internal/tty')).current();
    return (fd === 0 ? job.stdin : fd === 1 ? job.stdout : job.stderr).isTTY === true;
}
