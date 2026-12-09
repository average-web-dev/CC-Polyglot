// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/tty.ts — the computer's TTYs and the jobs (processes) running on them.
//
// TTYs: one TTY object (/rom/lib/tty) per native TTY, so the stream state of a TTY (flowing, listeners) is shared by
// everyone using it. The first console of the screen is the computer's TTY; this module takes over the screen.
//
// Jobs: a running program is a job (a process) — its stdin / stdout / stderr (each a TTY stream, a pipe or a file,
// #68), its controlling TTY (or none), process group and session, argv, working directory and exit code. The job is
// the *context* of the thread running the program (internal/loop.setContext), so every thread, timer and listener the
// program creates belongs to it, and `process` (/rom/lib/process) always means the calling program's job. The bios,
// the OS layer and everything outside a program run as the root job (pid 0).
//
// start() runs a program as a job, like a child process: in a thread of its own; when its stdin is its controlling
// TTY, with a fresh stdin (cooked, not flowing). After main() (or the module's top-level code) returns, the job keeps
// running while it has ref'd pending work, as a Node process would (#46): a pending (ref'd) timer, a blocked callback
// or pending /promises operation, a child thread, or stdin it reads (each stdin listener holds a keep-alive handle
// while stdin flows). If main() returns a promise (`async main`, #44), its rejection is the program's error. When
// nothing is left, or on process.exit(), the job's thread is stopped: every system.on listener, unref'd timer,
// promise reaction or thread it left behind is discarded.
//
// The process model itself is the kernel's (Phase 18.1, the native `internal/kernel`, Java `Kernel`): the process table
// (pid, ppid, pgid, sid, argv, cwd, TTY, state, service), sessions and process groups, the TTYs' foreground groups,
// and signals. A Job is the program's own JS state next to its kernel process (streams, listeners, TTY modes, waiters).
//
// Signals (#68) are delivered by the kernel with Node's default actions (kill()): SIGKILL / SIGHUP / SIGINT / SIGQUIT /
// SIGTERM / SIGUSR1 / SIGUSR2 / SIGPIPE end the job (exit code 128 + the number), SIGSTOP / SIGTSTP stop its thread
// tree (nothing of it runs) and SIGCONT continues it. Listeners added with process.on('SIGTERM') & co. replace the
// default action (except for SIGKILL, SIGSTOP; SIGCONT continues anyway) and run soon, as a strand of the job's thread
// (they may block). Process groups and sessions are as on Linux: a TTY has a session and a foreground process group;
// Ctrl+C (`terminate`) sends it SIGINT and Ctrl+Z (`tty_suspend`) SIGTSTP (the kernel routes them once the OS called
// handleSignals()), and only its listeners get what is typed on the TTY. An interactive shell runs each command in a
// process group of its own (runForeground) and gets the TTY back when it ends or stops.
//
// On GraalJS (Phase 18.5) a job is a process of a context of its own: start() hands the kernel the program and its
// streams as descriptors (native TTYs and pipes pass as they are, a file by its path, any other stream through a pipe
// the parent copies from), and the child runs /rom/os/process, which makes its Job from them (`self`) and imports the
// program. The parent's Job of a child is a handle: the kernel reports its state changes (`cc:child`, waitChild), and
// waiting blocks in the kernel instead of a nested event loop. The child runs its own 'exit' and signal listeners and
// reports its own failure (hooks of internal/process); the parent restores the terminal and reports a signal that
// ended it.

import events from 'internal/events';
import kernel from 'internal/kernel';
import loop from 'internal/loop';
import nativeSystem from 'internal/system';
import pty from 'internal/pty';
import screen from 'screen';
import { TTY, CSI as TTY_CSI } from '/rom/lib/tty';
import { PipeReadStream } from '/rom/lib/internal/stream';
import { Signal } from '/rom/lib/system';
import { signalExitCode } from '/rom/lib/internal/constants';
import { GRAAL } from '/rom/lib/internal/engine';
import {
    createPipe, discardOutput, emptyInput, FileWriteStream, NullWriteStream, PipeWriteStream,
} from '/rom/lib/internal/stream';

export const CSI = TTY_CSI;

/** What a job writes to: a TTY's stdout/stderr, a pipe, a file. */
export interface OutputStream {
    readonly fd: number;
    readonly isTTY: boolean;
    write(chunk: string | Uint8Array, encoding?: string | ((err: Error | null) => void), callback?: (err: Error | null) => void): boolean;
}

/** A job's standard streams. */
export interface Stdio {
    stdin: PipeReadStream;
    stdout: OutputStream;
    stderr: OutputStream;
}

/** The streams of a TTY, as a job's stdio. */
export function ttyStdio(tty: TTY): Stdio {
    return { stdin: tty.stdin, stdout: tty.stdout, stderr: tty.stderr };
}

/** How a job ended. */
export interface JobResult {
    /** The exit code (process.exit, process.exitCode; 1 if it failed; 128 + n for signal n). */
    code: number;
    /** The error the program failed with (including the error a signal ended it with). */
    error?: unknown;
    /** The signal that ended it, if one did. */
    signal?: SignalName;
}

type SignalListener = (signal: SignalName, number: number) => void;

/** The TTY state a job ran with and the state it was started from (job control: stop and continue). */
interface TtyModes {
    raw: boolean;
    protocol: 'kitty' | 'legacy';
    flowing: boolean | null;
    /** What the device has switched on (alternate screen, mouse reports, bracketed paste), as escape sequences. */
    terminal: string;
}

// ── Jobs ─────────────────────────────────────────────────────────────────────────

/** A running program (a process): its own JS state, next to its process in the kernel. */
export class Job {
    readonly id: number;
    stdin: PipeReadStream;
    stdout: OutputStream;
    stderr: OutputStream;
    /** The controlling terminal: Ctrl+C / Ctrl+Z on it signal the job while it is in the foreground (null: none). */
    readonly tty: TTY | null;
    /** The process group: signalled together, and the unit a TTY's foreground is made of. */
    readonly pgid: number;
    /** The session: a shell, a service, a program on another TTY start one. */
    readonly sid: number;
    /** The pid of the program that started this one (process.ppid; 0: the root, i.e. the OS). */
    readonly ppid: number;
    /** When it was created, in milliseconds since the epoch (Date.now()). */
    readonly startTime: number;
    #argv: string[];
    #cwd: string;
    #service: string | undefined = undefined;
    #background = false;
    /**
     * Environment variables of this job and its children, over the shared ones of `env` (null: none). An undefined
     * value hides the shared one (unset).
     */
    env: Record<string, string | undefined> | null;
    /** process.exitCode. */
    exitCode: number | undefined = undefined;
    /** Set by process.exit(). */
    exiting = false;
    exitRequest = 0;
    /** Set when the promise returned by main() rejected. */
    failure: { error: unknown } | null = null;
    /** process.on('exit') listeners, called with the exit code when the program has ended. */
    exitListeners: ((code: number) => void)[] = [];
    /** process.on('SIGTERM' | …) listeners, by signal (signalsChanged() tells the kernel). */
    signalListeners: Partial<Record<SignalName, SignalListener[]>> = {};
    /** How it ended, once it did. */
    result: JobResult | undefined = undefined;
    /** The TTY modes it was started from, and its own while it is stopped (job control). */
    savedModes: TtyModes | null = null;
    stoppedModes: TtyModes | null = null;
    /** Called once when it stops, continues or ends. */
    watchers: (() => void)[] = [];
    /** GraalJS: running its 'exit' listeners (process.exit there sets the code). */
    inExitListeners = false;
    /** GraalJS: what the parent closes once the child ended (a keep-alive handle, pipes it copies). */
    cleanup: (() => void)[] = [];

    constructor(info: ProcessInfo, stdio: Stdio, tty: TTY | null, argv: string[], cwd: string,
        env: Record<string, string | undefined> | null = null) {
        this.id = info.pid;
        this.ppid = info.ppid;
        this.pgid = info.pgid;
        this.sid = info.sid;
        this.startTime = info.startTime;
        this.stdin = stdio.stdin;
        this.stdout = stdio.stdout;
        this.stderr = stdio.stderr;
        this.tty = tty;
        this.#argv = argv;
        this.#cwd = cwd;
        this.env = env;
    }

    /** process.argv (the kernel keeps the one assigned last, for system.processes()). */
    get argv(): string[] { return this.#argv; }
    set argv(value: string[]) {
        this.#argv = value;
        kernel.setArgv(this.id, value);
    }

    /** The working directory (process.cwd()). */
    get cwd(): string { return this.#cwd; }
    set cwd(value: string) {
        this.#cwd = value;
        kernel.setCwd(this.id, value);
    }

    /** CC: the service it runs as (see /rom/lib/internal/services). */
    get service(): string | undefined { return GRAAL ? kernel.info(this.id)?.service ?? this.#service : this.#service; }
    set service(value: string | undefined) {
        this.#service = value;
        kernel.setService(this.id, value);
    }

    /** Whether it is stopped (SIGSTOP, SIGTSTP) until SIGCONT. */
    get stopped(): boolean { return kernel.isStopped(this.id); }

    /**
     * Started in the background by a shell (`cmd &`, `bg`): it does not take over its TTY's modes, and leaves them
     * alone when it ends.
     */
    get background(): boolean {
        // Once it ended the kernel forgets it: what it was then still decides about the TTY's modes.
        let value = kernel.isBackground(this.id);
        if (value !== undefined) this.#background = value;
        return this.#background;
    }
    set background(value: boolean) {
        kernel.setBackground(this.id, value);
        this.#background = value;
    }
}


/** The job of the calling thread: the program it belongs to, or the root job (on GraalJS: this process's). */
export function current(): Job {
    if (GRAAL) return self;
    let context = loop.context();
    return context instanceof Job ? context : root;
}

// ── TTYs ─────────────────────────────────────────────────────────────────────────

const ttys: { [id: number]: TTY } = {};

/** The stdin listeners of the job `owner` get what is typed on the TTY `id` only if it is in its foreground group. */
function streamOptions(id: number) {
    return { owner: () => current().id, accept: (owner: number) => kernel.acceptsInput(id, owner) };
}

/** The TTY object for a native TTY (one per native TTY, so everyone shares its stream state). */
export function ttyOf(handle: TtyHandle): TTY {
    let id = handle.getId();
    let tty = ttys[id];
    if (tty === undefined) tty = ttys[id] = TTY.from(handle, streamOptions(id));
    return tty;
}

// Rhino only (green threads, blocking on a promise): loaded on first use, as every module costs a GraalJS process
// that starts a program about 0.2 ms (Phase 18.6c).
const parallel = () => require('parallel') as typeof import('parallel');
const unwrap = <T>(promise: PromiseLike<T>): T => (require('async') as typeof import('async')).unwrap(promise);

/** A new virtual TTY whose stdin listeners belong to the program adding them. */
export function createVirtual(columns?: number, rows?: number): TTY {
    return ttyOf(pty.create(columns, rows));
}

/** A console of the screen, as a TTY. */
export function console(index: number): TTY {
    return ttyOf(screen.getConsole(index));
}

/** The computer's TTY: the first console of the screen, which this module shows from now on. */
export const terminal = console(0);
// On GraalJS a child process (a context of its own) must not take over the screen again.
if (!GRAAL || kernel.pid() === 0) screen.activate();

/** The root job: the bios, the OS layer and everything not run as a program. Its stdio is the first console. */
export const root = new Job(kernel.info(0)!, ttyStdio(terminal), null, ['bash'], '/');

/** GraalJS: the job of this process (a child process makes it from what its parent handed it). */
const self: Job = GRAAL && kernel.pid() !== 0 ? childJob() : root;

/** The column of the cursor on the calling program's terminal (0 at the start of a line, or for a virtual TTY). */
export function cursorColumn(): number {
    let job = current();
    let tty = job.tty ?? (job.stdout === terminal.stdout ? terminal : null);
    return tty?.cursorColumn() ?? 0;
}

/** Whether a program is running on `tty` (the OS starts a shell on a console only while it is free). */
export function inUse(tty: TTY): boolean {
    return kernel.inUse(tty.handle.getId());
}

/** The foreground process group of `tty`, or undefined if no session controls it. */
export function foreground(tty: TTY): number | undefined {
    return kernel.foreground(tty.handle.getId());
}

/** Make `pgid` the foreground process group of `tty` (tcsetpgrp), within the session that controls it. */
export function setForeground(tty: TTY, pgid: number): void {
    kernel.setForeground(tty.handle.getId(), pgid);
}

// ── Running programs ─────────────────────────────────────────────────────────────

const EXIT_SIGNAL = '__ccProcessExit';

/** The signal that ends a job: `code` null for a normal end (the job's code returned), else a process.exit code. */
function exitSignal(code: number | null): Error {
    let err = new Error(code === null ? 'job ended' : 'process.exit(' + code + ')');
    Object.defineProperty(err, EXIT_SIGNAL, { value: code });
    return err;
}

/**
 * If `e` is the signal that ends a job: the process.exit() code, or `null` for a normal end (use process.exitCode).
 * Otherwise undefined.
 */
export function exitCodeOf(e: unknown): number | null | undefined {
    if (e !== null && typeof e === 'object' && Object.prototype.hasOwnProperty.call(e, EXIT_SIGNAL)) {
        return (e as any)[EXIT_SIGNAL] as number | null;
    }
    return undefined;
}

/**
 * process.exit(): end the calling program with `code`, at once (as in Node): the program's thread fails with the end
 * signal, also when process.exit is called from a callback or another thread while the main code is blocked. Returns
 * the signal to throw, which unwinds the calling code.
 */
export function requestExit(code: number): Error {
    let job = current();
    job.exiting = true;
    job.exitRequest = code;
    if (GRAAL) {
        // In the 'exit' listeners: the code they end with (childExit).
        if (job.inExitListeners) {
            job.exitCode = code;
            throw exitSignal(code);
        }
        internalProcess().exit(code);
    }
    let signal = exitSignal(code);
    loop.exitContext(signal);
    return signal;
}

function isThenable(value: unknown): value is PromiseLike<unknown> {
    return value !== null && (typeof value === 'object' || typeof value === 'function')
        && typeof (value as { then?: unknown }).then === 'function';
}

/** Block the job's thread while it has ref'd pending work, then end it (always throws, see the header). */
function waitForJob(job: Job, result?: unknown): never {
    if (isThenable(result)) {
        result.then(undefined, (error: unknown) => {
            if (job.failure === null) job.failure = { error };
            loop.wakeIdle();
        });
    }
    while (!job.exiting && job.failure === null) {
        if (loop.waitIdle()) break;
    }
    if (!job.exiting && job.failure !== null) throw job.failure.error;
    throw exitSignal(job.exiting ? job.exitRequest : null);
}

/**
 * Format a program's error as a single `file:line: message` line. The location is taken from the first stack frame
 * outside the module loader, as errors created with `new Error()` carry no fileName/lineNumber of their own.
 */
export function formatError(fallbackFile: string, e: any): string {
    let msg = e?.message ?? String(e);
    let frames = String(e?.stack ?? '').split('\n');
    for (let frame of frames) {
        let m = /^\s*at (.+?):(\d+)(?: \(.*\))?$/.exec(frame)
            // GraalJS: `at fn (/path/file.js:line:column)` or `at /path/file.js:line:column`.
            ?? /^\s*at (?:.*? \()?(\/[^():]+):(\d+):\d+\)?$/.exec(frame);
        if (m && m[1] !== 'require-setup.js' && !m[1]!.startsWith('/rom/os/process.')) return `${m[1]}:${m[2]}: ${msg}`;
    }
    return `${fallbackFile}: ${msg}`;
}

/** How a job is created (see createJob). */
export interface JobOptions {
    /**
     * Start a new session (setsid) with `tty` as its controlling terminal (null: none, e.g. a service). The job leads
     * the session and a process group of its own, which becomes the TTY's foreground group. If another session
     * controls `tty` already (a shell on that console), the job does not take it over: it joins that session as a
     * background process group (it writes to the TTY, but its input and Ctrl+C stay with the TTY's foreground).
     */
    session?: { tty: TTY | null };
    /** Put the job into a process group of its own (an interactive shell does for each command). */
    group?: boolean;
    /** Put the job into this existing process group (the later commands of a shell's pipeline). */
    pgid?: number;
    /** Start it in the background (a shell's `cmd &`): see Job.background. Default: as the calling program. */
    background?: boolean;
    /** Environment variables for the job and its children, over the parent's. */
    env?: Record<string, string>;
}

/**
 * Create a job (not started yet) as a child of the calling program: by default in its process group and session,
 * with its controlling terminal.
 */
export function createJob(stdio: Stdio, argv: string[], cwd: string, options: JobOptions = {}): Job {
    let parent = current();
    let tty = options.session !== undefined ? options.session.tty : parent.tty;
    // A background subshell's programs are in the background too (the kernel inherits it): they must not take the
    // terminal's modes.
    let info = kernel.spawn({
        argv, cwd,
        ...(options.session !== undefined ? { session: { tty: tty === null ? null : tty.handle.getId() } } : {}),
        ...(options.group ? { group: true } : {}),
        ...(options.pgid !== undefined ? { pgid: options.pgid } : {}),
        ...(options.background !== undefined ? { background: options.background } : {}),
    });
    let env = parent.env === null && options.env === undefined ? null : { ...parent.env, ...options.env };
    return new Job(info, stdio, tty, argv, cwd, env);
}

// ── The process table ────────────────────────────────────────────────────────────
// The kernel's: every running program by pid (the root job, pid 0, included): system.processes(), process.kill(), ps
// and kill. A job is in it from its start until its end; the events process_start (info) and process_end (info, code)
// say when (system.on('processStart' | 'processEnd')). The Jobs of the running processes, by pid:

const table = new Map<number, Job>([[0, root]]);
if (self !== root) table.set(self.id, self);

/**
 * Tell listeners that `job` started or ended. A listener that throws is reported on the job's stderr: it must not keep
 * the job from being run or cleaned up.
 */
function announce(job: Job, info: ProcessInfo, result?: JobResult): void {
    try {
        if (result === undefined) events.emit('process_start', info);
        else events.emit('process_end', info, result.code);
    } catch (error: unknown) {
        job.stderr.write(formatError('<process event>', error) + '\n');
    }
}

/** A snapshot of `job` for programs (system.processes(), the process events); the kernel's while it runs. */
export function infoOf(job: Job): ProcessInfo {
    return kernel.info(job.id) ?? Object.freeze({
        pid: job.id, ppid: job.ppid, pgid: job.pgid, sid: job.sid, argv: Object.freeze([...job.argv]), cwd: job.cwd,
        tty: job.tty === null ? null : job.tty.handle.getId(), startTime: job.startTime, state: 'running' as const,
        ...(job.service === undefined ? {} : { service: job.service }),
    });
}

/** The running programs, by pid. */
export function processes(): Job[] {
    let jobs: Job[] = [];
    for (let pid of kernel.pids()) {
        let job = table.get(pid);
        if (job !== undefined) jobs.push(job);
    }
    return jobs;
}

/** The running program with `pid`, or undefined. */
export function processOf(pid: number): Job | undefined {
    return table.get(pid);
}

// ── Signals ──────────────────────────────────────────────────────────────────────

/** `signal` (a Signal number or Node's name) as a signal's name, or undefined if it names none. */
export function signalName(signal: unknown): SignalName | undefined {
    for (let [name, number] of Object.entries(Signal)) {
        if (signal === name || signal === number) return name as SignalName;
    }
    return undefined;
}

/** The signals process.on() can listen to: all but SIGKILL and SIGSTOP. */
export const CATCHABLE: readonly SignalName[] = Object.freeze(kernel.signals()
    .filter((signal) => signal.catchable).map((signal) => signal.name));

/** The signal `e` ends a program with (the error the kernel fails it with), or undefined. */
export function signalOf(e: unknown): SignalName | undefined {
    // On GraalJS a signal ends the process instead of throwing in a thread.
    return GRAAL ? undefined : kernel.signalOf(e);
}

/** Tell the kernel whether `job` listens to `signal` (its listeners then replace the default action). */
export function signalsChanged(job: Job, signal: SignalName): void {
    kernel.catchSignal(job.id, signal, (job.signalListeners[signal]?.length ?? 0) > 0);
}

/** Wake whoever waits for `job` to stop, continue or end. */
function notify(job: Job): void {
    let watchers = job.watchers;
    job.watchers = [];
    for (let watcher of watchers) watcher();
}

// The kernel runs a job's signal listeners through this dispatcher, as a strand of the job's thread (they may block),
// and says when a job stops or continues.
function dispatchSignal(job: Job, signal: SignalName): void {
    for (let listener of (job.signalListeners[signal] ?? []).slice()) listener(signal, Signal[signal]);
}

if (!GRAAL) kernel.onSignal((pid, signal) => {
    let job = table.get(pid);
    if (job !== undefined) dispatchSignal(job, signal);
});
if (!GRAAL) kernel.onStateChange((pid) => {
    let job = table.get(pid);
    if (job === undefined) return;
    // Called while the kernel delivers a signal (Ctrl+Z, kill): a failure here is reported, the signal still counts.
    try {
        notify(job);
    } catch (error: unknown) {
        terminal.stderr.write(formatError('<signal>', error) + '\n');
    }
});

/**
 * A program that stopped itself waits here until it is continued (the engine holds back the wake-up). Code that cannot
 * block (async code, a callback run by native code) goes on until it next waits.
 */
function holdSelf(): void {
    try {
        nativeSystem.sleep(1);
    } catch (error: unknown) {
        if (!/cannot be used inside/.test(String((error as { message?: unknown } | null)?.message))) throw error;
    }
}

/** After a signal: if it stopped the calling program itself, wait until it is continued. */
function holdIfStopped(): void {
    if (GRAAL) {
        // A process that stopped itself waits here, as on Unix: a parked host call returns only once it is continued.
        if (kernel.isStopped(kernel.pid())) nativeSystem.yield();
        return;
    }
    let job = current();
    if (job !== root && kernel.isStopped(job.id)) holdSelf();
}

/**
 * Send `signal` to `job` (the kernel decides: its listeners if it has some, else Node's default action — SIGKILL,
 * SIGHUP, SIGINT, SIGQUIT, SIGTERM, SIGUSR1, SIGUSR2, SIGPIPE end it (its process.on('exit') listeners run, except for
 * SIGKILL), SIGSTOP and SIGTSTP stop it, SIGCONT continues it and runs its listeners). Returns whether it was still
 * running.
 */
export function kill(job: Job, signal: SignalName): boolean {
    if (job.result !== undefined || job === root) return false;
    let sent = kernel.kill(job.id, signal);
    holdIfStopped();
    return sent;
}

/** Send `signal` to the process `pid` (any running one, not only a job of this process). */
export function killPid(pid: number, signal: SignalName): boolean {
    let job = table.get(pid);
    if (job !== undefined) return kill(job, signal);
    if (pid === 0) return false;
    let sent = kernel.kill(pid, signal);
    holdIfStopped();
    return sent;
}

/** Whether a process `pid` is running. */
export function exists(pid: number): boolean {
    return kernel.info(pid) !== undefined;
}

/** Whether a process other than the root is running in the process group `pgid`. */
export function groupExists(pgid: number): boolean {
    return kernel.list().some((info) => info.pgid === pgid && info.pid !== 0);
}

/**
 * Send `signal` to every job of the process group `pgid` (the caller last, as signalling it may unwind the calling
 * code). Returns whether there was one.
 */
export function killGroup(pgid: number, signal: SignalName): boolean {
    let sent = kernel.killGroup(pgid, signal);
    holdIfStopped();
    return sent;
}

/**
 * Called by the OS (init): from now on Ctrl+C / the terminate button reach the TTY's foreground process group as
 * SIGINT and Ctrl+Z as SIGTSTP (the kernel routes them). Until then (a test bios without the OS) the engine delivers
 * `terminate` itself.
 */
export function handleSignals(): void {
    kernel.handleSignals();
}

/** Called by the OS (init) once it is up: the root's work is no longer part of the boot (its time budget, GraalJS). */
export function endBoot(): void {
    kernel.endBoot();
}

// ── Starting and waiting ─────────────────────────────────────────────────────────

/** Whether `job` reads its controlling TTY (so it gets a fresh stdin, and the TTY's modes are restored after it). */
function onTerminal(job: Job): job is Job & { tty: TTY } {
    return job.tty !== null && job.stdin === job.tty.stdin;
}

/** Whether `job` owns its terminal's modes: it reads it and runs in the foreground. */
function ownsTerminal(job: Job): job is Job & { tty: TTY } {
    return onTerminal(job) && !job.background;
}

/** Give `job` a fresh stdin on its terminal (cooked, not flowing), remembering the modes to restore after it. */
function takeTerminal(job: Job & { tty: TTY }): void {
    let tty = job.tty;
    job.savedModes = modesOf(tty);
    tty.setRawMode(false);
    tty.stdin.setKeyboardProtocol('kitty');
    tty.stdin.setFlowing(null);
}

function modesOf(tty: TTY): TtyModes {
    return {
        raw: tty.isRaw, protocol: tty.stdin.getKeyboardProtocol(), flowing: tty.stdin.readableFlowing,
        terminal: tty.handle.getModes() ?? '',
    };
}

function applyModes(tty: TTY, modes: TtyModes): void {
    tty.stdin.setKeyboardProtocol(modes.protocol);
    tty.setRawMode(modes.raw);
    tty.stdin.setFlowing(modes.flowing);
}

/**
 * Switch off the terminal modes a program may have asked for and not undone (it was stopped, ended with process.exit(),
 * or its cleanup never ran): mouse reports and bracketed paste go off, alternate scroll on, and the alternate screen is
 * left (showing the shell's output, cursor and colours as before), so the shell is not left with them. Whoever wants
 * them again asks again (readline does when it resumes). Only on a TTY a device shows: on a virtual one the sequences
 * would end up in the captured output.
 */
function resetModes(tty: TTY): void {
    if (tty.cursorColumn() === undefined) return;
    tty.stdout.write(
        CSI.mouse(false) + CSI.bracketedPaste(false) + CSI.alternateScroll(true) + CSI.alternateScreen(false),
    );
}

/** How a job ended, from the error its thread ended with (undefined: none). */
function resultOf(job: Job, error: unknown): JobResult {
    let signal = signalOf(error);
    if (signal !== undefined) return { code: signalExitCode(Signal[signal]), error, signal };
    let code = exitCodeOf(error);
    if (error === undefined || code === null) return { code: job.exitCode ?? 0 };
    if (code !== undefined) return { code };
    return { code: 1, error };
}

/**
 * Call the job's process.on('exit') listeners with its exit code, as Node does when a process ends (normal end,
 * process.exit(), a failure, a signal), in a thread with the job as context (so `process` is still the program). They
 * may set process.exitCode or call process.exit(code) to change the code; a listener that throws fails the program.
 */
function emitExit(job: Job, result: JobResult): JobResult {
    let listeners = job.exitListeners;
    if (listeners.length === 0 || result.signal === 'SIGKILL') return result;
    job.exitListeners = [];
    job.exiting = false;
    job.exitCode = result.code;
    let error: unknown = undefined;
    try {
        parallel().waitForAll(() => {
            loop.setContext(job, job.tty?.handle.getId() ?? 0);
            // Not stopped any more, and a signal sent after the code ended does not change this result.
            kernel.exiting(job.id);
            for (let listener of listeners) listener(result.code);
        });
    } catch (e: unknown) {
        error = e;
    }
    let after = resultOf(job, error);
    // The program's own failure (or the signal it was killed with) is the one worth reporting.
    if (result.error === undefined) return after;
    if (result.signal !== undefined && after.error === undefined) return result;
    return { code: after.error !== undefined ? 1 : after.code, error: result.error, signal: result.signal };
}

/** The job's thread: load the program and run it, then wait while it has pending work. */
function body(job: Job, resolved: string, args: string[]): void {
    loop.setContext(job, job.tty?.handle.getId() ?? 0);
    // Throws the signal that ended it before it ran; a job stopped before is stopped now.
    kernel.attach(job.id);
    if (job.stopped) holdSelf();
    let mod = require.uncached(resolved) as any;
    let result: unknown = typeof mod?.main === 'function' ? mod.main(args, job.cwd) : undefined;
    waitForJob(job, result);
}

/**
 * Start the program at `resolved` (a path require.resolve returned) as `job` and return at once: it is in the process
 * table from now on, and runs in a new thread (below the calling one) whose context is the job. A supervising thread
 * waits for it and cleans up: the TTY modes it changed, its stdin listeners, its orphans. wait() waits for it.
 */
export function start(job: Job, resolved: string, args: string[]): void {
    if (GRAAL) {
        startProcess(job, resolved, args);
        return;
    }
    table.set(job.id, job);
    kernel.start(job.id);
    try {
        if (ownsTerminal(job)) takeTerminal(job);
        announce(job, infoOf(job));
        parallel().spawn(() => supervise(job, resolved, args));
    } catch (error: unknown) {
        if (job.savedModes !== null && job.tty !== null) applyModes(job.tty, job.savedModes);
        endJob(job, { code: 1, error });
        throw error;
    }
}

/** Forget `job`, created with createJob() and never started (its start failed): it gives up its group and session. */
export function discardJob(job: Job): void {
    if (!table.has(job.id) && job.result === undefined) kernel.exit(job.id);
}

/** Call `fn` once `job` has ended (at once if it has). */
export function whenEnded(job: Job, fn: (result: JobResult) => void): void {
    let check = () => {
        if (job.result !== undefined) fn(job.result);
        else job.watchers.push(check);
    };
    check();
}

function supervise(job: Job, resolved: string, args: string[]): void {
    let ended: JobResult = { code: 1 };
    let modesReset = false;
    try {
        let error: unknown = undefined;
        try {
            parallel().waitForAll(() => body(job, resolved, args));
        } catch (e: unknown) {
            error = e;
        }
        let result = ended = emitExit(job, resultOf(job, error));
        // Before an error is reported: on the alternate screen it would vanish with it.
        if (ownsTerminal(job)) {
            resetModes(job.tty);
            modesReset = true;
        }
        // A program interrupted with Ctrl+C is not reported (the TTY shows ^C), as in a shell; nor is one whose reader
        // went away (SIGPIPE).
        if (result.error === undefined || result.signal === 'SIGINT' || result.signal === 'SIGPIPE') return;
        // The program failed: report it on its stderr, on a row of its own (it may have stopped mid-line, at its
        // prompt).
        if (job.stderr.isTTY && (job.tty?.cursorColumn() ?? 0) > 0) job.stderr.write('\n');
        let message = result.signal !== undefined || (result.error as any)?.message === 'Terminated'
            ? (result.error as Error).message : formatError(resolved, result.error);
        job.stderr.write(message + '\n');
    } finally {
        // Programs this one ran (spawnSync, spawn) run in threads below its own: if it was killed, they died with it
        // before their own supervisor could clean up. They end here, children first, then this one.
        for (let orphan of descendantsOf(job).reverse()) {
            orphan.stdin.removeListenersOf(orphan.id);
            endJob(orphan, ended);
        }
        job.stdin.removeListenersOf(job.id);
        if (ownsTerminal(job)) {
            if (!modesReset) resetModes(job.tty);
            // A job that was stopped and ended in the background leaves the TTY to whoever has it now.
            if (job.savedModes !== null && job.stoppedModes === null) applyModes(job.tty, job.savedModes);
        }
        endJob(job, ended);
    }
}

/** The running programs `job` started, and theirs, … (parents before their children). */
function descendantsOf(job: Job): Job[] {
    let found: Job[] = [];
    let parents = new Set([job.id]);
    for (let other of processes()) {
        // Pids grow, so a parent is always seen before its children.
        if (other !== job && parents.has(other.ppid)) {
            found.push(other);
            parents.add(other.id);
        }
    }
    return found;
}

/** `job` has ended: out of the process table, announced, its TTY released when nobody else uses it. */
function endJob(job: Job, result: JobResult): void {
    if (!table.delete(job.id)) return;
    // An ended job is not stopped any more.
    let info = infoOf(job);
    if (info.state !== 'running') info = Object.freeze({ ...info, state: 'running' as const });
    let released = kernel.exit(job.id);
    job.result = result;
    announce(job, info, result);
    if (released >= 0) events.emit('tty_released', released);
    notify(job);
}

/**
 * Block the calling thread until `job` ended and return how; with `untilStopped`, also return (undefined) when it
 * stops.
 */
export function wait(job: Job, untilStopped = false): JobResult | undefined {
    waitAll([job], untilStopped);
    return job.result;
}

/** Block until every job of `group` ended; with `untilStopped`, also return once every one still running is stopped. */
export function waitAll(group: Job[], untilStopped = false): void {
    while (true) {
        let live = group.filter((job) => job.result === undefined);
        if (live.length === 0 || (untilStopped && live.every((job) => job.stopped))) return;
        if (GRAAL) {
            // Blocks in the kernel; a signal this process catches runs its listeners and comes back here (null).
            let statuses = kernel.waitChild();
            if (statuses !== null) applyStatuses(statuses);
            continue;
        }
        unwrap(new Promise<void>((resolve) => { for (let job of live) job.watchers.push(resolve); }));
    }
}

/** GraalJS: block until a child of this process changed, or one of the native `pipes` became readable. */
export function waitFor(pipes: number[]): void {
    let statuses = kernel.waitChild(pipes);
    if (statuses !== null) applyStatuses(statuses);
}

/**
 * Wait once until one of `group` stopped, continued or ended — for code that may be interrupted (the shell's `wait`:
 * `interrupted` is checked first, and on GraalJS a signal this process catches ends the wait). Returns false if a
 * signal interrupted it.
 */
export function waitOnce(group: Job[], interrupt?: (wake: () => void) => void): boolean {
    if (GRAAL) {
        let statuses = kernel.waitChild();
        if (statuses === null) return false;
        applyStatuses(statuses);
        return true;
    }
    let live = group.filter((job) => job.result === undefined);
    if (live.length === 0) return true;
    let interrupted = false;
    unwrap(new Promise<void>((resolve) => {
        interrupt?.(() => { interrupted = true; resolve(); });
        for (let job of live) job.watchers.push(resolve);
    }));
    return !interrupted;
}

/** Run the program at `resolved` as `job` and wait for it (start() and wait()). */
export function run(job: Job, resolved: string, args: string[]): JobResult {
    start(job, resolved, args);
    return wait(job)!;
}

/**
 * How a foreground job left the terminal: ended (its result), or stopped (Ctrl+Z, SIGSTOP; `stopped` true, `code`
 * 128 + SIGTSTP's number, as a shell's `$?`).
 */
export type ForegroundResult = JobResult & { stopped?: boolean };

/**
 * Wait while the jobs `group` (a shell's pipeline, one process group, already the TTY's foreground) run, then give
 * the TTY back to the caller's process group. Returns the last job's result, or `stopped` once all that still run
 * are stopped.
 */
export function waitForeground(group: Job[]): ForegroundResult {
    let tty = group[0]?.tty ?? null;
    let previous = current().pgid;
    try {
        waitAll(group, true);
    } finally {
        if (tty !== null) setForeground(tty, previous);
    }
    if (group.every((job) => job.result !== undefined)) return group[group.length - 1]!.result!;
    // Stopped: the jobs keep their TTY modes for later, the caller gets the ones it started them with (and not the
    // alternate screen or mouse reports they left on).
    for (let job of group) {
        if (job.result !== undefined || !ownsTerminal(job)) continue;
        job.stoppedModes = modesOf(job.tty);
        resetModes(job.tty);
        if (job.savedModes !== null) applyModes(job.tty, job.savedModes);
    }
    return { code: signalExitCode(Signal.SIGTSTP), stopped: true };
}

/**
 * Run a job as a shell's foreground command: it must have been created with `group: true`. Its group becomes the
 * foreground of its controlling TTY (so Ctrl+C / Ctrl+Z reach it, and it gets what is typed); the call returns when it
 * ends or stops, and the caller's group has the TTY again.
 */
export function runForeground(job: Job, resolved: string, args: string[]): ForegroundResult {
    if (job.tty !== null) setForeground(job.tty, job.pgid);
    start(job, resolved, args);
    return waitForeground([job]);
}

/**
 * Continue the jobs of a process group in the foreground (a shell's `fg`), stopped or running in the background: its
 * group becomes the TTY's foreground, the jobs get their terminal modes back, SIGCONT; returns as waitForeground().
 */
export function continueForeground(group: Job | Job[]): ForegroundResult {
    let jobs = Array.isArray(group) ? group : [group];
    let live = jobs.filter((job) => job.result === undefined);
    if (live.length === 0) return jobs[jobs.length - 1]!.result!;
    let first = live[0]!;
    live = groupMembers(live);
    if (first.tty !== null) setForeground(first.tty, first.pgid);
    for (let job of live) {
        if (job.background) {
            job.background = false;
            if (onTerminal(job) && job.stoppedModes === null) takeTerminal(job);
        }
        if (ownsTerminal(job) && job.stoppedModes !== null) {
            job.savedModes = modesOf(job.tty);
            applyModes(job.tty, job.stoppedModes);
            // Back on the alternate screen it is blank: a full-screen program redraws on SIGCONT.
            job.tty.stdout.write(job.stoppedModes.terminal);
            job.stoppedModes = null;
        }
    }
    killGroup(first.pgid, 'SIGCONT');
    return waitForeground(jobs);
}

/** `jobs` and the other running programs of their process group (what a subshell job started), in pid order. */
function groupMembers(jobs: Job[]): Job[] {
    let pgid = jobs[0]!.pgid;
    let members = new Set(jobs);
    for (let job of processes()) if (job.pgid === pgid && job.id !== 0 && job.result === undefined) members.add(job);
    return [...members].sort((a, b) => a.id - b.id);
}

/** Continue the stopped jobs of a process group in the background (a shell's `bg`). */
export function continueBackground(group: Job[]): void {
    let live = group.filter((job) => job.result === undefined);
    if (live.length === 0) return;
    for (let job of groupMembers(live)) job.background = true;
    killGroup(live[0]!.pgid, 'SIGCONT');
}

// ── GraalJS: a process per context (Phase 18.5) ──────────────────────────────────

/** One of the streams a parent hands a child process. */
type StreamDescriptor =
    | { tty: TtyHandle }
    | { pipe: PipeHandle }
    | { file: string; maxSize?: number }
    | { ignore: true };

/** What a parent hands its child (kernel.start's data). */
interface ChildData {
    /** The module to run, and its arguments. */
    program: string;
    args: string[];
    /** The controlling TTY. */
    tty: TtyHandle | null;
    stdin: StreamDescriptor;
    stdout: StreamDescriptor;
    stderr: StreamDescriptor;
    /** The environment: the parent's, with the job's own variables. */
    env: Record<string, string>;
}

/** The module every child process runs: it makes the child's Job (childJob) and imports the program. */
const PROCESS_MAIN = '/rom/os/process.js';

function internalProcess(): InternalProcessModule {
    return require('internal/process') as InternalProcessModule;
}

function envModule(): typeof import('/rom/lib/env') {
    return require('/rom/lib/env') as typeof import('/rom/lib/env');
}

/** The parent's stdin of a child as a descriptor. */
function describeInput(stream: PipeReadStream): StreamDescriptor {
    let tty = (stream as PipeReadStream & { nativeTty?: TtyHandle | null }).nativeTty;
    if (tty !== undefined && tty !== null) return { tty };
    return { pipe: stream.pipe };
}

/** An output stream of the parent as a descriptor; `cleanup` collects what to close once the child ended. */
function describeOutput(stream: OutputStream, fd: 1 | 2, cleanup: (() => void)[]): StreamDescriptor {
    let tty = (stream as OutputStream & { nativeTty?: TtyHandle }).nativeTty;
    if (tty !== undefined) return { tty };
    if (stream instanceof PipeWriteStream) return { pipe: stream.pipe };
    if (stream instanceof FileWriteStream) {
        return stream.maxSize === undefined ? { file: stream.path } : { file: stream.path, maxSize: stream.maxSize };
    }
    if (stream instanceof NullWriteStream) return { ignore: true };
    // Any other stream (a program's own object): the child writes to a pipe, which this process copies from.
    let pipe = createPipe({ owner: () => current().id }, fd);
    pipe.readable.on('data', (chunk: string) => { stream.write(chunk); });
    cleanup.push(() => pipe.writable.end());
    return { pipe: pipe.writable.pipe };
}

function inputFrom(descriptor: StreamDescriptor): PipeReadStream {
    if ('tty' in descriptor) return ttyOf(descriptor.tty).stdin;
    if ('pipe' in descriptor) return new PipeReadStream(descriptor.pipe, { owner: () => current().id });
    return emptyInput({ owner: () => current().id });
}

function outputFrom(descriptor: StreamDescriptor, fd: 1 | 2): OutputStream {
    if ('tty' in descriptor) return fd === 1 ? ttyOf(descriptor.tty).stdout : ttyOf(descriptor.tty).stderr;
    if ('pipe' in descriptor) {
        let stream = new PipeWriteStream(descriptor.pipe, fd);
        // As on Linux: writing to a pipe its reader closed ends the writer (`yes | head`).
        stream.onBrokenPipe = () => { kernel.kill(kernel.pid(), 'SIGPIPE'); };
        return stream;
    }
    if ('file' in descriptor) return new FileWriteStream(descriptor.file, { flags: 'a', maxSize: descriptor.maxSize }, fd);
    return discardOutput(fd);
}

/** The Job of this child process, from what its parent handed it. */
function childJob(): Job {
    let data = kernel.startData() as ChildData | null | undefined;
    let info = kernel.info(kernel.pid())!;
    if (data == null || typeof data !== 'object' || typeof data.program !== 'string') {
        // A process started without the ROM's data (internal/kernel used directly): the first console.
        return new Job(info, ttyStdio(terminal), null, [...info.argv], info.cwd);
    }
    // Nulls do not survive the trip through the kernel (they arrive as undefined).
    let tty = data.tty == null ? null : ttyOf(data.tty);
    let stdio: Stdio = { stdin: inputFrom(data.stdin), stdout: outputFrom(data.stdout, 1), stderr: outputFrom(data.stderr, 2) };
    return new Job(info, stdio, tty, [...info.argv], info.cwd);
}

/** Whether this process listens to `cc:child` (once it started a child). */
let reaping = false;

function reapAll(): void {
    applyStatuses(kernel.reap());
}

/** Start `job` as a process of its own: the child imports `resolved` and calls its main(args, cwd). */
function startProcess(job: Job, resolved: string, args: string[]): void {
    let cleanup: (() => void)[] = [];
    let data: ChildData;
    try {
        let env: Record<string, string> = {};
        for (let [name, value] of Object.entries({ ...envModule().all(), ...current().env, ...job.env })) {
            if (value !== undefined) env[name] = value;
        }
        let stdout = describeOutput(job.stdout, 1, cleanup);
        data = {
            program: resolved, args, tty: job.tty?.handle ?? null, env,
            stdin: describeInput(job.stdin),
            stdout,
            stderr: job.stderr === job.stdout ? stdout : describeOutput(job.stderr, 2, cleanup),
        };
    } catch (error: unknown) {
        for (let fn of cleanup) fn();
        throw error;
    }
    table.set(job.id, job);
    try {
        if (ownsTerminal(job)) takeTerminal(job);
        if (!reaping) {
            reaping = true;
            events.on('cc:child', reapAll);
        }
        // What the child's runtime writes itself (an error before its streams exist) goes to its stdout / stderr too.
        kernel.start(job.id, {
            program: PROCESS_MAIN, env: data.env, data,
            stdout: nativeSink(data.stdout, 1), stderr: nativeSink(data.stderr, 2),
        });
    } catch (error: unknown) {
        for (let fn of cleanup) fn();
        if (job.savedModes !== null && job.tty !== null) applyModes(job.tty, job.savedModes);
        table.delete(job.id);
        kernel.exit(job.id);
        job.result = { code: 1, error };
        notify(job);
        throw error;
    }
    // A running child keeps this process alive, as in Node.
    let handle = loop.handle();
    cleanup.push(() => loop.handleClose(handle));
    job.cleanup = cleanup;
}

/** The native stream behind a descriptor, for the child's runtime ('inherit': the parent's). */
function nativeSink(descriptor: StreamDescriptor, fd: 1 | 2): PipeHandle | 'inherit' | 'ignore' {
    if ('tty' in descriptor) return fd === 1 ? descriptor.tty.getStdout() : descriptor.tty.getStderr();
    if ('pipe' in descriptor) return descriptor.pipe;
    return 'ignore' in descriptor ? 'ignore' : 'inherit';
}

/** The message of a signal that ended a process ("Terminated"). */
function signalMessage(signal: SignalName): string {
    return kernel.signals().find((info) => info.name === signal)?.message ?? signal;
}

/** Apply the state changes the kernel reported for this process's children. */
function applyStatuses(statuses: readonly KernelChildStatus[]): void {
    for (let status of statuses) {
        let job = table.get(status.pid);
        if (job === undefined || job === self) continue;
        // A Java null (no signal) arrives as null.
        let signal = status.signal ?? undefined;
        if (status.state !== 'exited') {
            notify(job);
            continue;
        }
        let result: JobResult = signal !== undefined
            ? { code: status.code, signal, error: new Error(signalMessage(signal)) }
            : { code: status.code };
        if (ownsTerminal(job)) {
            resetModes(job.tty);
            if (job.savedModes !== null && job.stoppedModes === null) applyModes(job.tty, job.savedModes);
        }
        // The child reports its own failure; one a signal ended is reported here (not SIGINT: the TTY shows ^C). A
        // background job's end is the shell's to report, at its next prompt (as in bash): written now, it would land
        // after the prompt.
        if (result.signal !== undefined && result.signal !== 'SIGINT' && result.signal !== 'SIGPIPE' && !job.background) {
            try {
                if (job.stderr.isTTY && (job.tty?.cursorColumn() ?? 0) > 0) job.stderr.write('\n');
                job.stderr.write(signalMessage(result.signal) + '\n');
            } catch {
                // Its stderr is gone (a closed pipe): nothing to report to.
            }
        }
        table.delete(job.id);
        job.result = result;
        for (let fn of job.cleanup.splice(0)) fn();
        notify(job);
    }
}

/**
 * GraalJS: run this child process's program (called by /rom/os/process): its 'exit' and signal listeners, and the
 * report of its failure, are this module's.
 */
export async function runChild(): Promise<void> {
    let job = self;
    let data = kernel.startData() as ChildData | null;
    if (job === root || data == null) throw new Error('not a child process');
    let program = data.program;
    let env = envModule();
    for (let [name, value] of Object.entries(data.env)) env.set(name, value);
    internalProcess().setHooks({
        exit: (code) => childExit(job, code),
        signal: (name) => dispatchSignal(job, name),
        uncaught: (error) => childFailed(job, program, error),
    });
    // The process stays alive while the program loads (its top-level await included).
    let handle = loop.handle();
    let mod: { main?: unknown; default?: unknown };
    try {
        // Not `import()`: this module is compiled for Rhino too, which cannot parse it.
        mod = await internalProcess().importModule(program) as { main?: unknown; default?: unknown };
    } finally {
        loop.handleClose(handle);
    }
    let main = typeof mod.main === 'function' ? mod.main
        : mod.default !== null && (typeof mod.default === 'object' || typeof mod.default === 'function')
            ? (mod.default as { main?: unknown }).main : undefined;
    if (typeof main !== 'function') return;
    let result: unknown = main(data.args, job.cwd);
    if (isThenable(result)) result.then(undefined, (error: unknown) => internalProcess().fail(error));
}

/** The child's uncaught error: reported on its stderr, after the terminal modes it left on (as supervise() does). */
function childFailed(job: Job, program: string, error: unknown): void {
    if (exitCodeOf(error) !== undefined) return;
    job.failure = { error };
    if (ownsTerminal(job)) resetModes(job.tty);
    if (job.stderr.isTTY && (job.tty?.cursorColumn() ?? 0) > 0) job.stderr.write('\n');
    job.stderr.write(formatError(program, error) + '\n');
}

/** How long the children a GraalJS job leaves behind have between SIGTERM and SIGKILL. */
const CHILD_TERMINATE_GRACE_MS = 2000;

/** The child ends with `code` (undefined: its natural end): its 'exit' listeners run; the final code. */
function childExit(job: Job, code: number | undefined): number {
    let result = code ?? job.exitCode ?? 0;
    let listeners = job.exitListeners;
    job.exitListeners = [];
    job.exitCode = result;
    job.inExitListeners = true;
    try {
        for (let listener of listeners) listener(result);
        result = job.exitCode ?? result;
    } catch (error: unknown) {
        let exit = exitCodeOf(error);
        if (exit !== undefined) {
            result = exit ?? job.exitCode ?? result;
        } else {
            job.stderr.write(formatError('<exit listener>', error) + '\n');
            result = 1;
        }
    } finally {
        job.inExitListeners = false;
    }
    // As on Rhino, where they are threads of the job: its children of its own session end with it (not detached ones,
    // services, or programs on another TTY's session). SIGTERM first, so that they can clean up; the kernel sends
    // SIGKILL to those still running after the grace period (reviewed by the user, 2026-12-09).
    for (let child of table.values()) {
        if (child !== job && child.ppid === job.id && child.sid === job.sid && child.result === undefined) {
            kernel.terminate(child.id, CHILD_TERMINATE_GRACE_MS);
        }
    }
    return result;
}
