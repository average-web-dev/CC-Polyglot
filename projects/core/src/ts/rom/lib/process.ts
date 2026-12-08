// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/process.ts — Node's `process`, for what a computer has: the program's streams (stdin/stdout/stderr: a
// TTY, a pipe or a file), its arguments and working directory, environment variables, exit codes, signals and timing.
//
// One object for the whole computer, installed as the global `process` by the bios (and returned by
// `require('process')`); it always means the *calling* program (see the jobs in /rom/lib/internal/tty): each program
// has its own streams, argv, working directory and exit code, so chdir() in a program does not move its shell. Signals
// work as in Node: process.on('SIGTERM', …) replaces the default action, process.kill(pid, signal) sends one. Things a
// computer does not have (memory usage, …) are deliberately absent rather than faked.

import * as jobs from '/rom/lib/internal/tty';
import * as env from '/rom/lib/env';

import fs from 'fs';
import events from 'internal/events';
import system from 'system';
import { validateFunction, validateInteger, validateOneOf, validateString } from '/rom/lib/internal/validators';
import { ERR_UNKNOWN_SIGNAL } from '/rom/lib/internal/errors';
import { Signal } from '/rom/lib/system';

/** Normalise `p` against the current directory. */
function resolvePath(p: string): string {
    let cwd = jobs.current().cwd;
    let raw = (p.startsWith('/') ? '' : cwd.replace(/\/$/, '') + '/') + p;
    let out: string[] = [];
    for (let seg of raw.split('/')) {
        if (seg === '' || seg === '.') continue;
        if (seg === '..') out.pop(); else out.push(seg);
    }
    return '/' + out.join('/');
}

function chdir(directory: string): void {
    validateString(directory, 'directory');
    let target = resolvePath(directory);
    let isDirectory = false;
    let exists = false;
    try {
        isDirectory = fs.statSync(target).isDirectory();
        exists = true;
    } catch {
        exists = false;
    }
    if (!isDirectory) {
        let code = exists ? 'ENOTDIR' : 'ENOENT';
        let err = new Error(`${code}: ${exists ? 'not a directory' : 'no such file or directory'}, `
            + `chdir '${jobs.current().cwd}' -> '${directory}'`);
        (err as any).code = code;
        (err as any).syscall = 'chdir';
        (err as any).path = directory;
        throw err;
    }
    jobs.current().cwd = target;
}

/** The calling program's own variables (child_process `env`, a service unit's), if it has `name`. */
function overlayOf(name: string): Record<string, string | undefined> | undefined {
    let overlay = jobs.current().env;
    return overlay !== null && Object.prototype.hasOwnProperty.call(overlay, name) ? overlay : undefined;
}

function envGet(name: string): string | undefined {
    let overlay = overlayOf(name);
    if (overlay !== undefined) return overlay[name];
    let value = env.get(name);
    return value === null ? undefined : value;
}

/**
 * process.env: a live view of the `env` module (PATH included, which mirrors require.paths), under the variables the
 * program was given of its own (child_process `env`, a service unit's `env`).
 */
const envProxy = new Proxy({} as Record<string, string | undefined>, {
    get(_target, name) {
        return typeof name === 'string' ? envGet(name) : undefined;
    },
    set(_target, name, value) {
        if (typeof name !== 'string') return true;
        let overlay = overlayOf(name);
        if (overlay !== undefined) overlay[name] = String(value); else env.set(name, String(value));
        return true;
    },
    deleteProperty(_target, name) {
        if (typeof name !== 'string') return true;
        let overlay = overlayOf(name);
        // A variable of the program's own: removed for it (and its children), the shared one stays.
        if (overlay === undefined) env.unset(name);
        else if (env.has(name)) overlay[name] = undefined;
        else delete overlay[name];
        return true;
    },
    has(_target, name) {
        return typeof name === 'string' && envGet(name) !== undefined;
    },
    ownKeys() {
        let all: Record<string, string | undefined> = { ...env.all(), ...jobs.current().env };
        return Object.keys(all).filter((name) => all[name] !== undefined);
    },
    getOwnPropertyDescriptor(_target, name) {
        if (typeof name !== 'string') return undefined;
        let value = envGet(name);
        if (value === undefined) return undefined;
        return { value, writable: true, enumerable: true, configurable: true };
    },
});

function hrtime(previous?: [number, number]): [number, number] {
    let now = Date.now();
    let seconds = Math.floor(now / 1000);
    let nanos = (now % 1000) * 1e6;
    if (previous !== undefined) {
        seconds -= previous[0];
        nanos -= previous[1];
        if (nanos < 0) { seconds--; nanos += 1e9; }
    }
    return [seconds, nanos];
}
hrtime.bigint = function (): bigint {
    return BigInt(Date.now()) * BigInt(1000000);
};

/** `signal` (a Signal or Node's name) as a signal's name; undefined for 0 (only test that the process exists). */
function toSignalName(signal: unknown): SignalName | undefined {
    if (signal === 0) return undefined;
    let name = jobs.signalName(signal);
    if (name !== undefined) return name;
    if (typeof signal !== 'number') validateString(signal, 'signal');
    throw new ERR_UNKNOWN_SIGNAL(String(signal));
}

const ERRNO = { ESRCH: -3, EPERM: -1, EINVAL: -22 } as const;

/** A Node-style system error (`kill ESRCH`), with `code`, `errno` and `syscall`. */
function systemError(code: keyof typeof ERRNO, syscall: string): Error {
    let err = new Error(`${syscall} ${code}`);
    Object.assign(err, { code, errno: ERRNO[code], syscall });
    return err;
}

/** The events `process` emits: 'exit', and the signals that can be caught. */
const PROCESS_EVENTS: readonly string[] = ['exit', ...jobs.CATCHABLE];

type AnyListener = ((...args: any[]) => void) & { listener?: (...args: any[]) => void };
type ProcessEvent = 'exit' | SignalName;

/** The calling program's listeners of `event`. */
function listenersOf(event: ProcessEvent, create: boolean): AnyListener[] {
    if (event === 'SIGKILL' || event === 'SIGSTOP') throw systemError('EINVAL', 'uv_signal_start');
    validateOneOf(event, 'event', PROCESS_EVENTS);
    let job = jobs.current();
    if (event === 'exit') return job.exitListeners;
    let listeners = job.signalListeners[event];
    if (listeners === undefined) {
        listeners = [];
        if (create) job.signalListeners[event] = listeners;
    }
    return listeners;
}

/** After the listeners of `event` changed: tell the kernel whether the program catches the signal. */
function listenersChanged(event: ProcessEvent): void {
    if (event !== 'exit') jobs.signalsChanged(jobs.current(), event);
}

function addListener(event: ProcessEvent, listener: (...args: any[]) => void): Process {
    let listeners = listenersOf(event, true);
    validateFunction(listener, 'listener');
    listeners.push(listener);
    listenersChanged(event);
    return proc;
}

function removeListener(event: ProcessEvent, listener: (...args: any[]) => void): Process {
    let listeners = listenersOf(event, false);
    for (let i = listeners.length - 1; i >= 0; i--) {
        if (listeners[i] === listener || listeners[i].listener === listener) {
            listeners.splice(i, 1);
            listenersChanged(event);
            break;
        }
    }
    return proc;
}

// A pipe or a file is typed as a TTY stream too (as @types/node does): its isTTY is false and the TTY-only methods
// (setRawMode, cursorTo, columns, …) are missing.
const proc: Process = {
    get stdin() { return jobs.current().stdin as unknown as TtyReadStream; },
    get stdout() { return jobs.current().stdout as unknown as TtyWriteStream; },
    get stderr() { return jobs.current().stderr as unknown as TtyWriteStream; },

    get argv() { return jobs.current().argv; },
    set argv(value: string[]) { jobs.current().argv = value; },
    get argv0() { return jobs.current().argv[0] ?? 'bash'; },
    execArgv: [],
    env: envProxy,
    platform: 'computercraft',
    get pid() { return jobs.current().id; },
    get ppid() { return jobs.current().ppid; },
    get exitCode() { return jobs.current().exitCode; },
    set exitCode(value: number | undefined) { jobs.current().exitCode = value; },

    cwd(): string { return jobs.current().cwd; },
    chdir,

    exit(code?: number): never {
        if (code !== undefined) proc.exitCode = code;
        let exitCode = typeof proc.exitCode === 'number' ? proc.exitCode : 0;
        // Outside of a program (the bios, the OS layer) the whole computer is the process.
        if (jobs.current() === jobs.root) system.shutdown();
        throw jobs.requestExit(exitCode);
    },

    on: addListener as Process['on'],
    addListener: addListener as Process['addListener'],
    once: function (event: ProcessEvent, listener: (...args: any[]) => void): Process {
        validateFunction(listener, 'listener');
        let wrapper: AnyListener = (...args: any[]) => {
            removeListener(event, wrapper);
            listener(...args);
        };
        wrapper.listener = listener;
        return addListener(event, wrapper);
    } as Process['once'],
    off: removeListener as Process['off'],
    removeListener: removeListener as Process['removeListener'],
    listenerCount(event: ProcessEvent): number {
        return listenersOf(event, false).length;
    },

    kill(pid: number, signal: Signal | SignalName | 0 = Signal.SIGTERM): true {
        validateInteger(pid, 'pid');
        let name = toSignalName(signal);
        // A negative pid is a process group, as on POSIX.
        if (pid < 0) {
            if (!jobs.processes().some((job) => job.pgid === -pid && job.id !== 0)) throw systemError('ESRCH', 'kill');
            if (name !== undefined) jobs.killGroup(-pid, name);
            return true;
        }
        let job = jobs.processOf(pid);
        if (job === undefined) throw systemError('ESRCH', 'kill');
        // Signal 0 only checks that the process exists (and may be signalled), as in Node.
        if (pid === 0) throw systemError('EPERM', 'kill');
        if (name !== undefined) jobs.kill(job, name);
        return true;
    },

    nextTick: function (callback: (...args: any[]) => void, ...args: any[]): void {
        events.queueMicrotask(() => callback(...args));
    } as Process['nextTick'],

    hrtime,

    uptime(): number { return system.clock(); },

    emitWarning(warning: string | Error, type?: string, code?: string): void {
        let message = typeof warning === 'string' ? warning : warning.message;
        let name = typeof warning === 'string' ? (type ?? 'Warning') : (warning.name || 'Warning');
        jobs.current().stderr.write(`${code !== undefined ? `[${code}] ` : ''}${name}: ${message}\n`);
    },
};

// The module is the process object itself (`require('process') === process`), as in Node: not a namespace of named
// exports, so it is the module's value (Node's "module.exports" export).
export { proc as 'module.exports' };
