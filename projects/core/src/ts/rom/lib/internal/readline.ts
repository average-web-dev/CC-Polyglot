// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/readline.ts — the `readline` module (/rom/lib/readline.ts re-exports it): a port of Node's readline (lib/internal/readline/interface.js): line input with editing,
// history and tab completion on top of a terminal stream (process.stdin / process.stdout). The line editor itself is
// Java's (`internal/lineeditor`, shared with Lua's readline); this module keeps the streams, events, the history list
// and the completer.
//
//   const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
//   const name = rl.question('Name? ');          // blocks the process (CC: Polyglot's default)
//   rl.question('Name? ', (name) => { … });      // Node's callback form
//   rl.on('line', (line) => { … }); rl.prompt(); // event form; the program keeps running until rl.close()
//
// `require('readline/promises')` has the same Interface with a promise-returning question().
//
// Differences from Node: question() without a callback blocks and returns the answer; an interface ignores input while
// it is paused (process.stdin is shared with the shell); there is no kill ring, undo or reverse search.

import { EventEmitter } from '/rom/lib/internal/emitter';
import * as tty from '/rom/lib/tty';
import { InputDecoder, InputType, isModifierKey, SEQUENCE_TIMEOUT_MS } from '/rom/lib/internal/keys';
import lineEditor from 'internal/lineeditor';
import * as timers from '/rom/lib/timers';
import * as util from '/rom/lib/internal/util/inspect';
import { callable } from '/rom/lib/internal/callable';
import events from 'internal/events';
import { AbortError, ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE, ERR_USE_AFTER_CLOSE } from '/rom/lib/internal/errors';

const kHistorySize = 30;

// ── Cursor helpers (module functions in Node) ────────────────────────────────────

function callbackLater(callback: unknown): void {
    if (typeof callback === 'function') events.queueMicrotask(() => (callback as (e: null) => void)(null));
}

export function cursorTo(stream: Writable | null | undefined, x: number, y?: number | (() => void), callback?: () => void): boolean {
    if (typeof y === 'function') { callback = y; y = undefined; }
    if (Number.isNaN(x)) throw new ERR_INVALID_ARG_VALUE('x', x);
    if (Number.isNaN(y as number)) throw new ERR_INVALID_ARG_VALUE('y', y);
    if (stream === null || stream === undefined || (typeof x !== 'number' && typeof y !== 'number')) {
        callbackLater(callback);
        return true;
    }
    return stream.write(tty.CSI.cursorTo(x, y as number | undefined), callback);
}

export function moveCursor(stream: Writable | null | undefined, dx: number, dy: number, callback?: () => void): boolean {
    if (stream === null || stream === undefined || !(dx || dy)) {
        callbackLater(callback);
        return true;
    }
    return stream.write(tty.CSI.moveCursor(dx, dy), callback);
}

export function clearLine(stream: Writable | null | undefined, dir: number, callback?: () => void): boolean {
    if (stream === null || stream === undefined) {
        callbackLater(callback);
        return true;
    }
    return stream.write(tty.CSI.clearLine(dir), callback);
}

export function clearScreenDown(stream: Writable | null | undefined, callback?: () => void): boolean {
    if (stream === null || stream === undefined) {
        callbackLater(callback);
        return true;
    }
    return stream.write(tty.CSI.clearScreenDown, callback);
}

// ── Keys ─────────────────────────────────────────────────────────────────────────

/**
 * Call `onInput` for each key press and each (bracketed) paste in the input of `stream`: a TTY stream (process.stdin)
 * delivers them as 'keydown' / 'paste' events; any other stream is decoded from its 'data', where a key's sequence may
 * arrive in pieces. Releases and modifier keys alone are skipped. Returns the events and listeners to add.
 */
function inputListeners(
    stream: ReadableInput, onInput: (input: TtyKeyInput | TtyPasteInput) => void,
): [string, (...args: any[]) => void][] {
    let press = (key: TtyKeyInput) => { if (!isModifierKey(key.code)) onInput(key); };
    if (stream instanceof tty.ReadStream) return [['keydown', press], ['paste', onInput]];
    let decoder = new InputDecoder();
    let timer: Timeout | undefined;
    let deliver = (inputs: TtyInput[]) => {
        for (let input of inputs) {
            if (input.type === InputType.KEY_DOWN) press(input);
            else if (input.type === InputType.PASTE) onInput(input);
        }
    };
    return [['data', (data: string | Uint8Array) => {
        let text = typeof data === 'string' ? data : String.fromCharCode.apply(null, Array.prototype.slice.call(data));
        if (timer !== undefined) timers.clearTimeout(timer);
        timer = undefined;
        deliver(decoder.feed(text));
        if (decoder.timesOut) {
            timer = timers.setTimeout(() => {
                timer = undefined;
                deliver(decoder.flush());
            }, SEQUENCE_TIMEOUT_MS);
            timer.unref();
        }
    }]];
}

/**
 * Ask the terminal for bracketed pastes while the interface reads (so pasted text is inserted as it is, not taken as
 * keys), as bash does; and stop when it pauses, so programs run meanwhile get pastes as typed text.
 */
function bracketedPaste(self: InterfaceImpl, on: boolean): void {
    if (self.terminal && self.output !== null && self.output !== undefined && self.output.isTTY === true) {
        self.output.write(tty.CSI.bracketedPaste(on));
    }
}

// ── Interface ────────────────────────────────────────────────────────────────────

/** The class below (`Interface` is also the global type of readline interfaces). */
type InterfaceImpl = Interface;

function useAfterClose(): Error {
    return new ERR_USE_AFTER_CLOSE('readline');
}

function setRawMode(self: InterfaceImpl, mode: boolean): boolean | undefined {
    let wasRaw = self.input.isRaw;
    if (typeof self.input.setRawMode === 'function') self.input.setRawMode(mode);
    return wasRaw;
}

function writeToOutput(self: InterfaceImpl, text: string): void {
    if (text !== '' && self.output !== null && self.output !== undefined) self.output.write(text);
}

function columns(self: InterfaceImpl): number {
    let output = self.output;
    if (output && typeof output.columns === 'number' && output.columns > 0) return output.columns;
    return Infinity;
}

/** Tell the editor the output's width (it draws the line wrapped at it). */
function syncColumns(self: InterfaceImpl): void {
    let width = columns(self);
    self._editor.setColumns(width === Infinity ? 0 : width);
}

function onLine(self: InterfaceImpl, line: string): void {
    let callback = self._questionCallback;
    if (callback !== null) {
        self._questionCallback = null;
        self._questionCancel = null;
        self.setPrompt(self._oldPrompt);
        callback(line);
    } else {
        self.emit('line', line);
    }
}

/** An entered line: into the history (whose listeners may change it), then a new line, then handed on. */
function acceptLine(self: InterfaceImpl, line: string): void {
    let entries = self._editor.remember(self.history, self.historySize, self.removeHistoryDuplicates);
    if (entries !== null) {
        self.history.splice(0, self.history.length, ...entries);
        self.emit('history', self.history);
    }
    self.clearLine();
    onLine(self, line);
}

/** Do what the editor asks for after a key: write its output, then accept, complete, browse the history … */
function handle(self: InterfaceImpl, step: LineEditorStep): void {
    for (;;) {
        writeToOutput(self, step.output);
        switch (step.action) {
            case 'accept':
                acceptLine(self, step.line as string);
                if (step.rest === null) return;
                // The rest of typed text after its line ending.
                step = self._editor.type(step.rest);
                continue;
            case 'interrupt':
                if (self.listenerCount('SIGINT') > 0) self.emit('SIGINT');
                else self.close();
                return;
            case 'close':
                self.close();
                return;
            case 'previous':
            case 'next':
                writeToOutput(self, self._editor.recall(self.history, step.action));
                return;
            case 'complete':
                tabComplete(self, step.line as string, step.repeated);
                return;
            default:
                return;
        }
    }
}

function completes(self: InterfaceImpl): boolean {
    return typeof self.completer === 'function' && self.isCompletionEnabled;
}

function tabCompletionError(self: InterfaceImpl, err: unknown): void {
    writeToOutput(self, `\r\nTab completion error: ${util.inspect(err)}\r\n`);
    writeToOutput(self, self._editor.refresh());
}

function tabComplete(self: InterfaceImpl, text: string, repeated: boolean): void {
    let completer = self.completer as Completer;
    let apply = (value: CompleterResult | undefined) => {
        if (value === undefined || value === null || !value[0] || value[0].length === 0) return;
        writeToOutput(self, self._editor.complete(value[0], value[1], repeated));
    };
    if (completer.length === 2) {
        // Node's callback form: completer(line, (err, result) => …).
        (completer as (line: string, cb: (err: Error | null, result?: CompleterResult) => void) => void)(text, (err, result) => {
            if (err) tabCompletionError(self, err);
            else apply(result);
        });
        return;
    }
    let value: CompleterResult | Promise<CompleterResult>;
    try {
        value = (completer as (line: string) => CompleterResult | Promise<CompleterResult>)(text);
    } catch (err) {
        tabCompletionError(self, err);
        return;
    }
    if (value !== null && typeof value === 'object' && typeof (value as Promise<CompleterResult>).then === 'function') {
        (value as Promise<CompleterResult>).then(apply, (err) => tabCompletionError(self, err));
    } else {
        apply(value as CompleterResult);
    }
}

/**
 * question() without a callback. The process cannot wait in a nested event loop for the keys that edit a line,
 * so it reads one line from its input directly, as the TTY's line discipline edits it (cooked mode).
 */
function questionSync(self: InterfaceImpl, query: string): string {
    let input = self.input as { readSync?: () => string | undefined; setRawMode?: (raw: boolean) => void; isRaw?: boolean };
    if (typeof input.readSync !== 'function') throw new Error('readline: question() needs a callback for this input');
    let paused = self.paused;
    self.pause();
    let raw = input.isRaw === true;
    if (raw) input.setRawMode?.(false);
    writeToOutput(self, query);
    try {
        return (input.readSync() ?? '').replace(/\r?\n$/, '');
    } finally {
        if (raw) input.setRawMode?.(true);
        if (!paused) self.resume();
    }
}

function askQuestion(self: InterfaceImpl, query: string, callback: (answer: string) => void,
                     cancel: ((reason: Error) => void) | null): void {
    if (self._questionCallback !== null) {
        self.prompt();
        return;
    }
    self._oldPrompt = self.getPrompt();
    self.setPrompt(query);
    self._questionCallback = callback;
    self._questionCancel = cancel;
    self.prompt();
}

class Interface extends EventEmitter {
    declare input: ReadableInput;
    declare output: Writable | null | undefined;
    declare completer: Completer | undefined;
    declare history: string[];
    declare historySize: number;
    declare removeHistoryDuplicates: boolean;
    declare crlfDelay: number;
    declare tabSize: number;
    declare terminal: boolean;
    declare closed: boolean;
    declare paused: boolean;
    declare isCompletionEnabled: boolean;
    declare _editor: LineEditor;
    declare _oldPrompt: string;
    declare _questionCallback: ((answer: string) => void) | null;
    declare _questionCancel: ((reason: Error) => void) | null;
    declare _listeners: { event: string; fn: (...args: any[]) => void; target: 'input' | 'output' }[];

    constructor(input: ReadableInput | InterfaceOptions, output?: Writable | null, completer?: Completer, terminal?: boolean) {
        super();

        let history: string[] | undefined;
        let historySize: number | undefined;
        let removeHistoryDuplicates = false;
        let prompt = '> ';
        let crlfDelay: number | undefined;
        let tabSize = 8;

        if (input !== null && typeof input === 'object' && (input as InterfaceOptions).input !== undefined) {
            let options = input as InterfaceOptions;
            output = options.output;
            completer = options.completer;
            terminal = options.terminal;
            history = options.history;
            historySize = options.historySize;
            removeHistoryDuplicates = !!options.removeHistoryDuplicates;
            if (options.prompt !== undefined) prompt = options.prompt;
            crlfDelay = options.crlfDelay;
            if (options.tabSize !== undefined) tabSize = options.tabSize;
            input = options.input;
        }
        let inputStream = input as ReadableInput;
        if (inputStream === null || inputStream === undefined || typeof inputStream.on !== 'function') {
            throw new ERR_INVALID_ARG_TYPE('input', 'a readable stream', inputStream);
        }
        if (completer !== undefined && typeof completer !== 'function') throw new ERR_INVALID_ARG_VALUE('completer', completer);
        if (history === undefined) history = [];
        if (historySize === undefined) historySize = kHistorySize;
        if (typeof historySize !== 'number' || Number.isNaN(historySize) || historySize < 0) {
            throw new ERR_INVALID_ARG_VALUE('historySize', historySize, 'must be a non-negative number');
        }
        if (terminal === undefined && output !== null && output !== undefined) terminal = !!output.isTTY;

        this.input = inputStream;
        this.output = output;
        this.completer = completer;
        this.history = history;
        this.historySize = historySize;
        this.removeHistoryDuplicates = removeHistoryDuplicates;
        this.crlfDelay = crlfDelay ? Math.max(100, crlfDelay) : 100;
        this.tabSize = tabSize;
        this.terminal = !!terminal;
        this.closed = false;
        this.paused = false;
        this.isCompletionEnabled = true;
        this._editor = lineEditor.create({ prompt, tabSize, crlfDelay: this.crlfDelay });
        syncColumns(this);
        this._oldPrompt = '';
        this._questionCallback = null;
        this._questionCancel = null;
        this._listeners = [];

        let self = this;
        let listen = (target: 'input' | 'output', event: string, fn: (...args: any[]) => void) => {
            self._listeners.push({ event, fn, target });
            if (target === 'input') inputStream.on(event, fn); else (output as Writable).on!(event, fn);
        };

        if (!this.terminal) {
            listen('input', 'data', (data: string | Uint8Array) => {
                if (self.paused) return;
                let text = typeof data === 'string' ? data : String.fromCharCode.apply(null, Array.prototype.slice.call(data));
                for (let line of self._editor.lines(text)) onLine(self, line);
            });
            listen('input', 'end', () => {
                let rest = self._editor.rest();
                if (rest.length > 0) onLine(self, rest);
                self.close();
            });
        } else {
            for (let [event, listener] of inputListeners(inputStream, (input) => {
                // process.stdin is shared with the shell: an interface that is paused does not take part.
                if (self.paused || self.closed) return;
                // A paste is inserted as it is (a Tab does not complete); its line endings accept lines.
                if (input.type === InputType.PASTE) handle(self, self._editor.key(input.text, null, false));
                else handle(self, self._editor.press(input, completes(self)));
            })) {
                listen('input', event, listener);
            }
            listen('input', 'end', () => { self.close(); });
            setRawMode(this, true);
            bracketedPaste(this, true);
            if (output !== null && output !== undefined && typeof output.on === 'function') {
                listen('output', 'resize', () => {
                    syncColumns(self);
                    writeToOutput(self, self._editor.refresh());
                });
            }
        }

        if (typeof inputStream.resume === 'function') inputStream.resume();
    }

    setPrompt(prompt: string): void { this._editor.setPrompt(prompt); }
    getPrompt(): string { return this._editor.getPrompt(); }

    /** The line being edited. */
    get line(): string { return this._editor.getLine(); }
    set line(line: string) { this._editor.setLine(line); }
    /** The cursor within the line. */
    get cursor(): number { return this._editor.getCursor(); }
    set cursor(cursor: number) { this._editor.setCursor(cursor); }
    /** The history entry being shown, -1 for none. */
    get historyIndex(): number { return this._editor.getHistoryIndex(); }
    set historyIndex(index: number) { this._editor.setHistoryIndex(index); }

    prompt(preserveCursor?: boolean): void {
        if (this.closed) throw useAfterClose();
        if (this.paused) this.resume();
        if (this.terminal) {
            syncColumns(this);
            writeToOutput(this, this._editor.prompt(!!preserveCursor));
        } else {
            writeToOutput(this, this.getPrompt());
        }
    }

    question(query: string, callback: (answer: string) => void): void;
    question(query: string, options: object, callback: (answer: string) => void): void;
    question(query: string, options?: object): string;
    question(query: string, options?: unknown, callback?: (answer: string) => void): string | void {
        if (typeof options === 'function') { callback = options as (answer: string) => void; options = undefined; }
        if (this.closed) throw useAfterClose();
        if (typeof callback === 'function') {
            askQuestion(this, query, callback, null);
            return;
        }
        // No callback: block until the answer arrives (CC: Polyglot's blocking default), reading the input synchronously.
        return questionSync(this, query);
    }

    pause(): this {
        if (this.paused) return this;
        if (typeof this.input.pause === 'function') this.input.pause();
        bracketedPaste(this, false);
        this.paused = true;
        this.emit('pause');
        return this;
    }

    resume(): this {
        if (!this.paused) return this;
        if (typeof this.input.resume === 'function') this.input.resume();
        bracketedPaste(this, true);
        this.paused = false;
        this.emit('resume');
        return this;
    }

    write(data: string | null | undefined, key?: Partial<TtyKeyInput>): void {
        if (this.closed) throw useAfterClose();
        if (this.paused) this.resume();
        if (this.terminal) {
            handle(this, this._editor.key(data ?? null, key ?? null, completes(this)));
        } else if (typeof data === 'string') {
            for (let line of this._editor.lines(data)) onLine(this, line);
        }
    }

    clearLine(): void {
        writeToOutput(this, this._editor.clearLine());
    }

    getCursorPos(): CursorPos { return this._editor.getCursorPos(); }

    close(): void {
        if (this.closed) return;
        this.pause();
        if (this.terminal) setRawMode(this, false);
        for (let l of this._listeners) {
            if (l.target === 'input') this.input.removeListener(l.event, l.fn);
            else if (this.output && typeof this.output.removeListener === 'function') this.output.removeListener(l.event, l.fn);
        }
        this._listeners = [];
        this.closed = true;
        let cancel = this._questionCancel;
        this._questionCallback = null;
        this._questionCancel = null;
        if (cancel !== null) {
            cancel(new AbortError('The question was aborted, as the interface was closed'));
        }
        this.emit('close');
    }

    get columns(): number {
        return columns(this);
    }

    /** `for await (const line of rl)`: the lines, ending when the interface closes. */
    [Symbol.asyncIterator](): AsyncIterableIterator<string> {
        let self = this;
        let queue: string[] = [];
        let waiting: ((result: IteratorResult<string>) => void)[] = [];
        let done = this.closed;
        let onLineEvent = (line: string) => {
            let next = waiting.shift();
            if (next !== undefined) next({ value: line, done: false }); else queue.push(line);
        };
        let onClose = () => {
            done = true;
            while (waiting.length > 0) (waiting.shift() as (r: IteratorResult<string>) => void)({ value: undefined, done: true });
        };
        this.on('line', onLineEvent);
        this.on('close', onClose);
        let iterator: AsyncIterableIterator<string> = {
            next(): Promise<IteratorResult<string>> {
                if (queue.length > 0) return Promise.resolve({ value: queue.shift() as string, done: false });
                if (done) return Promise.resolve({ value: undefined, done: true });
                return new Promise((resolve) => { waiting.push(resolve); });
            },
            return(): Promise<IteratorResult<string>> {
                self.off('line', onLineEvent);
                self.off('close', onClose);
                self.close();
                return Promise.resolve({ value: undefined, done: true });
            },
            [Symbol.asyncIterator]() { return iterator; },
        };
        return iterator;
    }
}

// Like Node's readline.Interface, it also works without `new`.
const PublicInterface = callable(Interface) as unknown as InterfaceConstructor;

export function createInterface(input: ReadableInput | InterfaceOptions, output?: Writable | null, completer?: Completer,
                         terminal?: boolean): Interface {
    return new Interface(input as any, output, completer, terminal);
}

export { PublicInterface as Interface };
