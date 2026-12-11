// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Helpers for the stdio library tests (StdioLibraryTest), which mounts this module as /prelude.js next to the test
// program (/test.js). Run by ComputerBootstrap's test init (after /rom/os/init, which installs the `process` and `console`
// globals), which provides `assert(value, message)`.

const { EventEmitter } = require('/rom/lib/internal/emitter');

/** A writable stream collecting everything written to it. */
interface Sink extends Writable {
    out: string;
    readonly isTTY: boolean;
    readonly columns: number | undefined;
    on(): Sink;
    removeListener(): Sink;
}

/** A readable terminal-like source: emit('data', text) feeds it. */
interface Source extends InternalEventEmitter {
    isTTY: boolean;
    isRaw: boolean;
    paused: boolean;
    setRawMode(mode: boolean): Source;
    pause(): Source;
    resume(): Source;
}

/** An error thrown by the ROM libraries: Node-style errors carry a `code`. */
interface CodedError extends Error {
    code?: string;
}

function show(value: unknown): string {
    if (typeof value === 'string') return JSON.stringify(value);
    try {
        return String(value);
    } catch {
        // No toString (a null-prototype object, a module namespace).
        return Object.prototype.toString.call(value);
    }
}

function eq(actual: unknown, expected: unknown, message?: string): void {
    assert(actual === expected, (message ? message + ': ' : '') + 'expected ' + show(expected) + ', got ' + show(actual));
}

function matches(actual: unknown, pattern: RegExp, message?: string): void {
    assert(typeof actual === 'string' && pattern.test(actual),
        (message ? message + ': ' : '') + show(actual) + ' does not match ' + pattern);
}

function throws(fn: () => void, code?: string, message?: string): CodedError {
    try {
        fn();
    } catch (e) {
        let error = e as CodedError;
        if (code !== undefined) eq(error.code, code, message);
        return error;
    }
    assert(false, (message ? message + ': ' : '') + 'expected an error');
}

/** `throws` for a promise: the error it rejects with. */
async function rejects(promise: Promise<unknown>, code?: string, message?: string): Promise<CodedError> {
    try {
        await promise;
    } catch (e) {
        let error = e as CodedError;
        if (code !== undefined) eq(error.code, code, message);
        return error;
    }
    assert(false, (message ? message + ': ' : '') + 'expected a rejection');
}

/** Wait for `ticks` game ticks without blocking the process: its timers, listeners and children carry on. */
function sleep(ticks: number): Promise<void> {
    return (require('system/promises') as SystemModulePromises).sleep(ticks);
}

/**
 * Wait until `condition` holds, a tick at a time, for at most `ticks` ticks (another process may need a while to
 * start: GraalJS without a JIT).
 */
async function until(condition: () => boolean, ticks = 200): Promise<void> {
    for (let i = 0; i < ticks && !condition(); i++) await sleep(1);
}

function sink(columns?: number): Sink {
    let s: Sink = {
        out: '',
        isTTY: columns !== undefined,
        columns: columns,
        write: function (chunk) { s.out += chunk; return true; },
        on: function () { return s; },
        removeListener: function () { return s; },
    };
    return s;
}

function source(): Source {
    let e = new EventEmitter() as Source;
    e.isTTY = true;
    e.isRaw = false;
    e.paused = false;
    e.setRawMode = function (mode) { e.isRaw = mode; return e; };
    e.pause = function () { e.paused = true; return e; };
    e.resume = function () { e.paused = false; return e; };
    return e;
}

export { eq, matches, throws, rejects, sleep, until, sink, source };
