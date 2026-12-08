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
// Signals (#68) are delivered to jobs with Node's default actions (kill()): SIGKILL / SIGHUP / SIGINT / SIGQUIT /
// SIGTERM / SIGUSR1 / SIGUSR2 end the job (exit code 128 + the number), SIGSTOP / SIGTSTP stop its thread tree
// (internal/loop.stopContext: nothing of it runs) and SIGCONT continues it. Listeners added with process.on('SIGTERM')
// & co. replace the default action (except for SIGKILL, SIGSTOP; SIGCONT continues anyway) and run soon, as a strand
// of the job's thread (they may block). Process groups and sessions are as on Linux: a TTY has a session and a
// foreground process group; Ctrl+C (`terminate`) sends it SIGINT and Ctrl+Z (`tty_suspend`) SIGTSTP, and only its
// listeners get what is typed on the TTY. An interactive shell runs each command in a process group of its own
// (runForeground) and gets the TTY back when it ends or stops.

import events from 'internal/events';
import loop from 'internal/loop';
import nativeSystem from 'internal/system';
import parallel from 'parallel';
import pty from 'internal/pty';
import screen from 'screen';
import { unwrap } from 'async';
import { TTY, CSI as TTY_CSI } from '/rom/lib/tty';
import { PipeReadStream } from '/rom/lib/internal/stream';
import { Signal } from '/rom/lib/system';
import { signalExitCode } from '/rom/lib/internal/constants';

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

/** A running program (a process). */
export class Job {
    readonly id: number;
    stdin: PipeReadStream;
    stdout: OutputStream;
    stderr: OutputStream;
    /** The controlling terminal: Ctrl+C / Ctrl+Z on it signal the job while it is in the foreground (null: none). */
    readonly tty: TTY | null;
    /** The process group: signalled together, and the unit a TTY's foreground is made of. */
    pgid: number;
    /** The session: a shell, a service, a program on another TTY start one. */
    readonly sid: number;
    argv: string[];
    cwd: string;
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
    /** process.on('SIGTERM' | …) listeners, by signal. */
    signalListeners: Partial<Record<SignalName, SignalListener[]>> = {};
    /** The pid of the program that started this one (process.ppid; 0: the root, i.e. the OS). */
    readonly ppid: number;
    /** When it was created, in milliseconds since the epoch (Date.now()). */
    readonly startTime = Date.now();
    /** Whether it is stopped (SIGSTOP, SIGTSTP) until SIGCONT. */
    stopped = false;
    /** How it ended, once it did. */
    result: JobResult | undefined = undefined;
    /** CC: the service it runs as (see /rom/lib/internal/services). */
    service: string | undefined = undefined;
    /** A signal that ended it before its code ran. */
    pendingKill: Error | null = null;
    /** The TTY modes it was started from, and its own while it is stopped (job control). */
    savedModes: TtyModes | null = null;
    stoppedModes: TtyModes | null = null;
    /** Called once when it stops, continues or ends. */
    watchers: (() => void)[] = [];
    /**
     * Started in the background by a shell (`cmd &`, `bg`): it does not take over its TTY's modes, and leaves them
     * alone when it ends.
     */
    background = false;

    constructor(id: number, stdio: Stdio, tty: TTY | null, argv: string[], cwd: string, ppid: number, pgid: number,
        sid: number, env: Record<string, string | undefined> | null = null) {
        this.id = id;
        this.stdin = stdio.stdin;
        this.stdout = stdio.stdout;
        this.stderr = stdio.stderr;
        this.tty = tty;
        this.argv = argv;
        this.cwd = cwd;
        this.ppid = ppid;
        this.pgid = pgid;
        this.sid = sid;
        this.env = env;
    }
}

let nextJob = 1;

/** The job of the calling thread: the program it belongs to, or the root job. */
export function current(): Job {
    let context = loop.context();
    return context instanceof Job ? context : root;
}

// ── TTYs ─────────────────────────────────────────────────────────────────────────

const ttys: { [id: number]: TTY } = {};

/** The session and foreground process group of a TTY that is some session's controlling terminal. */
interface TtyControl {
    session: number;
    foreground: number;
}

const control = new Map<number, TtyControl>();

/** Whether the stdin listeners of the job `owner` get what is typed on the TTY `id`: only its foreground group's do. */
function acceptsInput(id: number, owner: number): boolean {
    let state = control.get(id);
    if (state === undefined) return true;
    let job = table.get(owner);
    return job === undefined || job.pgid === state.foreground || job.tty?.handle.getId() !== id;
}

function streamOptions(id: number) {
    return { owner: () => current().id, accept: (owner: number) => acceptsInput(id, owner) };
}

/** The TTY object for a native TTY (one per native TTY, so everyone shares its stream state). */
export function ttyOf(handle: TtyHandle): TTY {
    let id = handle.getId();
    let tty = ttys[id];
    if (tty === undefined) tty = ttys[id] = TTY.from(handle, streamOptions(id));
    return tty;
}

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
screen.activate();

/** The root job: the bios, the OS layer and everything not run as a program. Its stdio is the first console. */
export const root = new Job(0, ttyStdio(terminal), null, ['bash'], '/', 0, 0, 0);

/** The column of the cursor on the calling program's terminal (0 at the start of a line, or for a virtual TTY). */
export function cursorColumn(): number {
    let job = current();
    let tty = job.tty ?? (job.stdout === terminal.stdout ? terminal : null);
    return tty?.cursorColumn() ?? 0;
}

/** How many jobs have each TTY as their controlling terminal (by native id). */
const users: { [id: number]: number } = {};

/** Whether a program is running on `tty` (the OS starts a shell on a console only while it is free). */
export function inUse(tty: TTY): boolean {
    return (users[tty.handle.getId()] ?? 0) > 0;
}

/** The foreground process group of `tty`, or undefined if no session controls it. */
export function foreground(tty: TTY): number | undefined {
    return control.get(tty.handle.getId())?.foreground;
}

/** Make `pgid` the foreground process group of `tty` (tcsetpgrp), within the session that controls it. */
export function setForeground(tty: TTY, pgid: number): void {
    let state = control.get(tty.handle.getId());
    if (state !== undefined) state.foreground = pgid;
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
        let m = /^\s*at (.+?):(\d+)(?: \(.*\))?$/.exec(frame);
        if (m && m[1] !== 'require-setup.js') return `${m[1]}:${m[2]}: ${msg}`;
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
    let id = nextJob++;
    let tty = parent.tty;
    let sid = parent.sid;
    let pgid = parent.pgid;
    if (options.session !== undefined) {
        tty = options.session.tty;
        let owner = tty === null ? undefined : control.get(tty.handle.getId());
        if (owner !== undefined && table.has(owner.session)) {
            sid = owner.session;
            pgid = id;
        } else {
            sid = pgid = id;
            if (tty !== null) control.set(tty.handle.getId(), { session: id, foreground: id });
        }
    } else if (options.pgid !== undefined) {
        pgid = options.pgid;
    } else if (options.group) {
        pgid = id;
    }
    let env = parent.env === null && options.env === undefined ? null : { ...parent.env, ...options.env };
    let job = new Job(id, stdio, tty, argv, cwd, parent.id, pgid, sid, env);
    // A background subshell's programs are in the background too: they must not take the terminal's modes.
    job.background = options.background ?? parent.background;
    return job;
}

// ── The process table ────────────────────────────────────────────────────────────
// Every running program by pid (the root job, pid 0, included): system.processes(), process.kill(), ps and kill. A job
// is in it from its start until its end; the events process_start (info) and process_end (info, code) say when
// (system.on('processStart' | 'processEnd')).

const table = new Map<number, Job>([[0, root]]);

/**
 * Tell listeners that `job` started or ended. A listener that throws is reported on the job's stderr: it must not keep
 * the job from being run or cleaned up.
 */
function announce(job: Job, result?: JobResult): void {
    try {
        if (result === undefined) events.emit('process_start', infoOf(job));
        else events.emit('process_end', infoOf(job), result.code);
    } catch (error: unknown) {
        job.stderr.write(formatError('<process event>', error) + '\n');
    }
}

/** A snapshot of `job` for programs (system.processes(), the process events). */
export function infoOf(job: Job): ProcessInfo {
    return Object.freeze({
        pid: job.id, ppid: job.ppid, pgid: job.pgid, sid: job.sid, argv: Object.freeze([...job.argv]), cwd: job.cwd,
        tty: job.tty === null ? null : job.tty.handle.getId(), startTime: job.startTime,
        state: job.stopped ? 'stopped' as const : 'running' as const,
        ...(job.service === undefined ? {} : { service: job.service }),
    });
}

/** The running programs, by pid. */
export function processes(): Job[] {
    return [...table.values()].sort((a, b) => a.id - b.id);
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

/** The message a program a signal ended reports (as a shell prints it). */
const SIGNAL_MESSAGES: Record<SignalName, string> = {
    SIGHUP: 'Hangup', SIGINT: 'Interrupted', SIGQUIT: 'Quit', SIGKILL: 'Killed', SIGUSR1: 'User defined signal 1',
    SIGUSR2: 'User defined signal 2', SIGPIPE: 'Broken pipe', SIGTERM: 'Terminated', SIGCONT: 'Continued', SIGSTOP: 'Stopped (signal)',
    SIGTSTP: 'Stopped',
};

/** The signals process.on() can listen to: all but SIGKILL and SIGSTOP. */
export const CATCHABLE: readonly SignalName[] = Object.freeze(Object.keys(Signal)
    .filter((name) => name !== 'SIGKILL' && name !== 'SIGSTOP') as SignalName[]);

const SIGNAL = '__ccSignal';

/** The signal `e` ends a program with (the error kill() fails it with), or undefined. */
export function signalOf(e: unknown): SignalName | undefined {
    if (e !== null && typeof e === 'object' && Object.prototype.hasOwnProperty.call(e, SIGNAL)) {
        return (e as any)[SIGNAL] as SignalName;
    }
    return undefined;
}

function signalError(signal: SignalName): Error {
    let error = new Error(SIGNAL_MESSAGES[signal]);
    Object.defineProperty(error, SIGNAL, { value: signal });
    return error;
}

/** Wake whoever waits for `job` to stop, continue or end. */
function notify(job: Job): void {
    let watchers = job.watchers;
    job.watchers = [];
    for (let watcher of watchers) watcher();
}

/** End `job` with `signal` at once, wherever it is blocked (exit code 128 + the number). */
function terminate(job: Job, signal: SignalName): void {
    let error = signalError(signal);
    // Before its code runs, the job cannot be failed yet: it ends as soon as it starts.
    if (!loop.failContext(job, error)) job.pendingKill = error;
    // Killing the calling program itself: unwind the calling code too, as process.exit() does.
    if (job === current()) throw error;
}

/** Stop `job` (SIGSTOP, SIGTSTP): nothing of it runs until it is continued. */
function stop(job: Job): void {
    if (job.stopped) return;
    job.stopped = true;
    loop.stopContext(job);
    notify(job);
    if (job === current()) holdSelf();
}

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

/** Continue `job` (SIGCONT). */
function resume(job: Job): void {
    if (!job.stopped) return;
    job.stopped = false;
    loop.continueContext(job);
    notify(job);
}

/** Run the job's listeners of `signal` soon, as a strand of its thread (they may block). */
function deliver(job: Job, signal: SignalName): void {
    loop.post(job, () => {
        for (let listener of (job.signalListeners[signal] ?? []).slice()) listener(signal, Signal[signal]);
    });
}

/**
 * Send `signal` to `job`, with Node's default action unless the job listens to it (process.on(signal)): SIGKILL,
 * SIGHUP, SIGINT, SIGQUIT, SIGTERM, SIGUSR1, SIGUSR2 end it (its process.on('exit') listeners run, except for
 * SIGKILL), SIGSTOP and SIGTSTP stop it, SIGCONT continues it (and runs its listeners). Returns whether it was still
 * running.
 */
export function kill(job: Job, signal: SignalName): boolean {
    if (job.result !== undefined || !table.has(job.id) || job === root) return false;
    let listening = (job.signalListeners[signal]?.length ?? 0) > 0;
    switch (signal) {
        case 'SIGKILL':
            terminate(job, signal);
            break;
        case 'SIGSTOP':
            stop(job);
            break;
        case 'SIGCONT':
            resume(job);
            if (listening) deliver(job, signal);
            break;
        default:
            if (listening) deliver(job, signal);
            else if (signal === 'SIGTSTP') stop(job);
            else terminate(job, signal);
    }
    return true;
}

/**
 * Send `signal` to every job of the process group `pgid` (the caller last, as signalling it may unwind the calling
 * code). Returns whether there was one.
 */
export function killGroup(pgid: number, signal: SignalName): boolean {
    let self = current();
    let members = processes().filter((job) => job.pgid === pgid && job !== root);
    for (let job of members) if (job !== self) kill(job, signal);
    if (members.indexOf(self) >= 0) kill(self, signal);
    return members.length > 0;
}

/** Ctrl+C / Ctrl+Z / the terminate button on the TTY `id` (0: the visible console): signal its foreground group. */
function ttySignal(id: number, signal: SignalName): void {
    if (id === 0) id = screen.getConsole(screen.getVisible()).getId();
    let state = control.get(id);
    if (state === undefined) return;
    try {
        killGroup(state.foreground, signal);
    } catch (error: unknown) {
        terminal.stderr.write(formatError('<signal>', error) + '\n');
    }
}

let signalsHandled = false;

/**
 * Called by the OS (init): from now on Ctrl+C / the terminate button reach the TTY's foreground process group as
 * SIGINT and Ctrl+Z as SIGTSTP. Until then (a test bios without the OS) the engine delivers `terminate` itself.
 */
export function handleSignals(): void {
    if (signalsHandled) return;
    signalsHandled = true;
    loop.handleSignals();
    events.on('terminate', (id: number) => ttySignal(id, 'SIGINT'));
    events.on('tty_suspend', (id: number) => ttySignal(id, 'SIGTSTP'));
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
 * or its cleanup never ran): mouse reports and bracketed paste go off and the alternate screen is left (showing the
 * shell's output, cursor and colours as before), so the shell is not left with them. Whoever wants them again asks
 * again (readline does when it resumes). Only on a TTY a device shows: on a virtual one the sequences would end up in
 * the captured output.
 */
function resetModes(tty: TTY): void {
    if (tty.cursorColumn() === undefined) return;
    tty.stdout.write(CSI.mouse(false) + CSI.bracketedPaste(false) + CSI.alternateScreen(false));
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
        parallel.waitForAll(() => {
            loop.setContext(job, job.tty?.handle.getId() ?? 0);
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
    if (job.pendingKill !== null) throw job.pendingKill;
    if (job.stopped) {
        loop.stopContext(job);
        holdSelf();
    }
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
    table.set(job.id, job);
    if (job.tty !== null) {
        let id = job.tty.handle.getId();
        users[id] = (users[id] ?? 0) + 1;
    }
    if (ownsTerminal(job)) takeTerminal(job);
    announce(job);
    parallel.spawn(() => supervise(job, resolved, args));
}

function supervise(job: Job, resolved: string, args: string[]): void {
    let ended: JobResult = { code: 1 };
    let modesReset = false;
    try {
        let error: unknown = undefined;
        try {
            parallel.waitForAll(() => body(job, resolved, args));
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
    job.result = result;
    job.stopped = false;
    announce(job, result);
    if (job.tty !== null) {
        let id = job.tty.handle.getId();
        let state = control.get(id);
        if (state !== undefined && state.session === job.id) control.delete(id);
        users[id] -= 1;
        if (users[id] <= 0) {
            delete users[id];
            events.emit('tty_released', id);
        }
    }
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
        unwrap(new Promise<void>((resolve) => { for (let job of live) job.watchers.push(resolve); }));
    }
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
