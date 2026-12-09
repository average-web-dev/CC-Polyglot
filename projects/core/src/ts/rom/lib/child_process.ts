// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/child_process.ts — Node's child_process for CC programs.
//
//   const child = spawn('ls', ['-l']);                         // output through a pipe
//   child.stdout.on('data', (d) => …); child.on('exit', (code) => …);
//   const { status, stdout } = spawnSync('ls', [], { stdio: 'pipe' });
//   exec('ls /rom', (err, stdout, stderr) => …);  execSync('echo hi');     // a command line, through bash -c
//   spawn('top', [], { stdio: TTY.from(monitor.getTty()) });              // CC: run a program on another TTY
//   run('edit', ['notes.txt']);                                // CC: run a program here, wait: its exit code
//
// A child is a program run as a job (see /rom/lib/internal/tty): a thread of its own whose `process` is the child's —
// its streams, argv, working directory (the parent's, or options.cwd), environment and exit code. It is in its
// parent's process group and session (signals for the group, Ctrl+C on the controlling TTY, reach both), unless
// `detached` (a session of its own without a controlling TTY). `stdio` picks its streams:
// - 'pipe': native pipes (#68); child.stdin writes to its stdin, child.stdout / child.stderr read what it writes; the
//   child sees `process.stdout.isTTY === false`;
// - 'inherit': the parent's streams (the default for spawnSync, as a shell runs its programs);
// - 'ignore': no input (end of input at once), output dropped;
// - an array [stdin, stdout, stderr] of those, or of streams (another child's stdout, a pipe's end);
// - a TTY (or a native TTY handle): a CC extension, e.g. a console of the screen or a monitor. Unless it is the
//   parent's controlling TTY, the child leads a new session there (it becomes the TTY's foreground, like a getty).
// A program that fails is reported on its own stderr and exits with code 1. A child keeps its parent running until it
// exits (as an un-unref'd Node child does).

import { resolveProgram } from '/rom/lib/internal/path';
import { EventEmitter } from '/rom/lib/internal/emitter';
import * as jobs from '/rom/lib/internal/tty';
import { TTY } from '/rom/lib/tty';
import { createPipe, discardOutput, emptyInput, PipeReadStream, PipeWriteStream } from '/rom/lib/internal/stream';
import parallel from 'parallel';
import { ERR_CHILD_PROCESS_STDIO_MAXBUFFER, ERR_INVALID_ARG_VALUE, ERR_UNKNOWN_SIGNAL } from '/rom/lib/internal/errors';
import { unwrap } from 'async';
import { validateArray, validateString } from '/rom/lib/internal/validators';
import { Signal } from '/rom/lib/system';
import { BASH, signalExitCode } from '/rom/lib/internal/constants';
import { GRAAL } from '/rom/lib/internal/engine';

/** Where one of a child's streams goes. */
export type StdioEntry = 'pipe' | 'inherit' | 'ignore' | null | undefined | PipeReadStream | jobs.OutputStream;

/** Where a child's stdin/stdout/stderr go. */
export type StdioOption = 'pipe' | 'inherit' | 'ignore' | TTY | TtyHandle | StdioEntry[];

export interface SpawnOptions {
    /** The child's working directory (default: the parent's). */
    cwd?: string;
    /** The child's streams (default 'pipe' for spawn/exec/execSync, 'inherit' for spawnSync). */
    stdio?: StdioOption;
    /** Run the child in a session of its own, without a controlling TTY (it gets no signals from the parent's TTY). */
    detached?: boolean;
    /** Environment variables for the child (and its children), over the shared ones of `env`. */
    env?: Record<string, string>;
}

export interface SpawnSyncOptions extends SpawnOptions {
    /** What the child reads on a piped stdin (spawnSync, execSync); its stdin ends after it. */
    input?: string | Uint8Array;
    /**
     * The most characters collected from a piped stdout or stderr (spawnSync, execSync, exec; default 1 MiB, as in
     * Node). Beyond it the child is killed (SIGTERM) and the error is ERR_CHILD_PROCESS_STDIO_MAXBUFFER.
     */
    maxBuffer?: number;
}

const DEFAULT_MAX_BUFFER = 1024 * 1024;

const owner = { owner: () => jobs.current().id };

function isTtyHandle(value: unknown): value is TtyHandle {
    return value !== null && typeof value === 'object' && typeof (value as TtyHandle).getStdin === 'function';
}

function isOutput(value: unknown): value is jobs.OutputStream {
    return value !== null && typeof value === 'object' && typeof (value as jobs.OutputStream).write === 'function';
}

/** The parent's ends of the pipes a child was given (stdio 'pipe'). */
interface ParentEnds {
    stdin: PipeWriteStream | null;
    stdout: PipeReadStream | null;
    stderr: PipeReadStream | null;
    /** The child's ends of its output pipes: closed when it exits, so the parent's streams end. */
    outputs: PipeWriteStream[];
}

function invalidStdio(stdio: unknown): never {
    throw new ERR_INVALID_ARG_VALUE('options.stdio', stdio,
        "must be 'pipe', 'inherit', 'ignore', a TTY or an array of those and streams");
}

/** The child's streams for `stdio` (not a TTY), and the parent's ends of its pipes. */
function streamsFor(stdio: StdioOption): { streams: jobs.Stdio; ends: ParentEnds } {
    let entries: StdioEntry[];
    if (typeof stdio === 'string') entries = [stdio, stdio, stdio];
    else if (Array.isArray(stdio)) entries = stdio;
    else invalidStdio(stdio);
    let parent = jobs.current();
    let ends: ParentEnds = { stdin: null, stdout: null, stderr: null, outputs: [] };

    let stdin: PipeReadStream;
    let entry = entries[0] ?? 'pipe';
    if (entry === 'pipe') {
        let pipe = createPipe(owner, 0);
        stdin = pipe.readable;
        ends.stdin = pipe.writable;
    } else if (entry === 'inherit') {
        stdin = parent.stdin;
    } else if (entry === 'ignore') {
        stdin = emptyInput(owner);
    } else if (entry instanceof PipeReadStream) {
        stdin = entry;
    } else {
        invalidStdio(stdio);
    }

    let output = (index: 1 | 2): jobs.OutputStream => {
        let entry = entries[index] ?? 'pipe';
        if (entry === 'pipe') {
            let pipe = createPipe(owner, index);
            if (index === 1) ends.stdout = pipe.readable; else ends.stderr = pipe.readable;
            ends.outputs.push(pipe.writable);
            return pipe.writable;
        }
        if (entry === 'inherit') return index === 1 ? parent.stdout : parent.stderr;
        if (entry === 'ignore') return discardOutput(index);
        if (isOutput(entry)) return entry;
        invalidStdio(stdio);
    };
    return { streams: { stdin, stdout: output(1), stderr: output(2) }, ends };
}

function prepare(program: string, args: string[], options: SpawnOptions, defaultStdio: StdioOption) {
    validateArray(args, 'args');
    let parent = jobs.current();
    let cwd = options.cwd ?? parent.cwd;
    // As in Node, a PATH given to the child is the one it is looked up on.
    let resolved = resolveProgram(program, cwd, options.env?.PATH);
    let stdio = options.stdio ?? defaultStdio;
    let jobOptions: jobs.JobOptions = { env: options.env };
    let streams: jobs.Stdio;
    let ends: ParentEnds = { stdin: null, stdout: null, stderr: null, outputs: [] };
    if (stdio instanceof TTY || isTtyHandle(stdio)) {
        let tty = stdio instanceof TTY ? stdio : jobs.ttyOf(stdio);
        streams = jobs.ttyStdio(tty);
        if (tty !== parent.tty) jobOptions.session = { tty };
    } else {
        ({ streams, ends } = streamsFor(stdio));
    }
    if (options.detached) jobOptions.session = { tty: null };
    let job = jobs.createJob(streams, ['bash', '/' + resolved.replace(/^\/+/, '')].concat(args), cwd, jobOptions);
    return { job, resolved, ends };
}

/**
 * A running (or finished) child program, as returned by spawn() and exec(). 'exit' says how it ended; 'close' follows
 * once its output (stdio 'pipe') has been delivered.
 */
export class ChildProcess extends EventEmitter {
    readonly pid: number;
    /** The child's controlling TTY (null: none). */
    readonly tty: TTY | null;
    /** For a piped stdin: write to the child (null otherwise). */
    readonly stdin: PipeWriteStream | null;
    /** For a piped stdout / stderr: what the child writes (null otherwise). */
    readonly stdout: PipeReadStream | null;
    readonly stderr: PipeReadStream | null;
    exitCode: number | null = null;
    signalCode: string | null = null;
    killed = false;
    #job: jobs.Job;
    #outputs: PipeWriteStream[];

    constructor(job: jobs.Job, ends: ParentEnds) {
        super();
        this.pid = job.id;
        this.tty = job.tty;
        this.#job = job;
        this.stdin = ends.stdin;
        this.stdout = ends.stdout;
        this.stderr = ends.stderr;
        this.#outputs = ends.outputs;
    }

    /**
     * Send the child a signal (default 'SIGTERM'), as process.kill(child.pid, signal). Returns false if it already
     * exited.
     */
    kill(signal: Signal | SignalName = Signal.SIGTERM): boolean {
        let name = jobs.signalName(signal);
        if (name === undefined) {
            if (typeof signal !== 'number') validateString(signal, 'signal');
            throw new ERR_UNKNOWN_SIGNAL(String(signal));
        }
        if (!jobs.kill(this.#job, name)) return false;
        if (name !== 'SIGCONT' && name !== 'SIGSTOP' && name !== 'SIGTSTP') this.killed = true;
        return true;
    }

    /** @internal */
    _exited(result: jobs.JobResult): void {
        if (result.signal !== undefined) this.signalCode = result.signal; else this.exitCode = result.code;
        for (let output of this.#outputs) output.end();
        this.emit('exit', this.exitCode, this.signalCode);
        let streams = [this.stdout, this.stderr].filter((s): s is PipeReadStream => s !== null);
        if (streams.length === 0) {
            this.emit('close', this.exitCode, this.signalCode);
            return;
        }
        // As in Node, 'close' comes once the child's output has been delivered: after its streams ended.
        let open = streams.length;
        let ended = () => {
            if (--open === 0) this.emit('close', this.exitCode, this.signalCode);
        };
        for (let stream of streams) {
            stream.once('end', ended);
            stream.resume();
        }
    }
}

/**
 * Start a program and return at once. The child runs in the background; its 'exit' event says how it ended. Without
 * a 'data' listener its piped output is kept until it is read.
 */
export function spawn(program: string, args: string[] = [], options: SpawnOptions = {}): ChildProcess {
    let { job, resolved, ends } = prepare(program, args, options, 'pipe');
    let child: ChildProcess;
    try {
        child = new ChildProcess(job, ends);
        jobs.start(job, resolved, args);
    } catch (error: unknown) {
        jobs.discardJob(job);
        throw error;
    }
    // On GraalJS the child is a process of its own, whose end the kernel reports.
    if (GRAAL) jobs.whenEnded(job, (result) => child._exited(result));
    else parallel.spawn(() => child._exited(jobs.wait(job)!));
    return child;
}

/** What spawnSync() returns. */
export interface SpawnSyncResult {
    pid: number;
    /** The exit code, or null if the program could not be started or a signal ended it. */
    status: number | null;
    /** The signal that ended it, or null. */
    signal: string | null;
    /** What the child wrote (stdio 'pipe'; '' otherwise). */
    stdout: string;
    stderr: string;
    /** Why the program could not be started (ENOENT). */
    error?: Error;
}

/** What a child writes to one piped stream, collected while it runs (so the child never waits on a full pipe). */
interface Collected {
    text: string;
    ended: boolean;
    waiters: (() => void)[];
}

/**
 * Collect `stream` (null: not piped) up to `maxBuffer` characters; beyond that the rest is read and dropped, and
 * `overflow` is called once.
 */
function collect(stream: PipeReadStream | null, name: 'stdout' | 'stderr', maxBuffer: number,
    overflow: (error: Error) => void): Collected {
    let state: Collected = { text: '', ended: stream === null, waiters: [] };
    if (stream === null) return state;
    let full = false;
    stream.on('data', (chunk: string) => {
        if (full) return;
        if (state.text.length + chunk.length > maxBuffer) {
            state.text += chunk.slice(0, maxBuffer - state.text.length);
            full = true;
            overflow(new ERR_CHILD_PROCESS_STDIO_MAXBUFFER(name));
            return;
        }
        state.text += chunk;
    });
    stream.on('end', () => {
        state.ended = true;
        for (let waiter of state.waiters.splice(0)) waiter();
    });
    return state;
}

/** GraalJS: a stream spawnSync reads itself (readAvailable). */
function reader(stream: PipeReadStream | null): Collected {
    return { text: '', ended: stream === null, waiters: [] };
}

/** GraalJS: read what `stream` has now into `state`, as collect() does. */
function readAvailable(state: Collected, stream: PipeReadStream | null, name: 'stdout' | 'stderr', maxBuffer: number,
    overflow: (error: Error) => void): void {
    while (!state.ended && stream !== null) {
        let chunk = stream.pipe.tryRead();
        if (chunk === undefined) {
            state.ended = true;
            return;
        }
        if (chunk === '') return;
        if (state.text.length >= maxBuffer) continue;
        if (state.text.length + chunk.length > maxBuffer) {
            state.text += chunk.slice(0, maxBuffer - state.text.length);
            overflow(new ERR_CHILD_PROCESS_STDIO_MAXBUFFER(name));
            continue;
        }
        state.text += chunk;
    }
}

/** Block until the collected streams ended (the child's output pipes are closed by then). */
function waitCollected(...streams: Collected[]): void {
    for (let state of streams) {
        if (!state.ended) unwrap(new Promise<void>((resolve) => state.waiters.push(resolve)));
    }
}

/** Run a program and wait for it (as a shell does: by default with the caller's streams). */
export function spawnSync(program: string, args: string[] = [], options: SpawnSyncOptions = {}): SpawnSyncResult {
    let prepared;
    try {
        prepared = prepare(program, args, options, 'inherit');
    } catch (e: any) {
        if (e?.code !== 'ENOENT') throw e;
        return { pid: 0, status: null, signal: null, stdout: '', stderr: '', error: e };
    }
    let { job, resolved, ends } = prepared;
    let maxBuffer = options.maxBuffer ?? DEFAULT_MAX_BUFFER;
    let error: Error | undefined;
    let overflow = (e: Error) => {
        if (error !== undefined) return;
        error = e;
        jobs.kill(job, 'SIGTERM');
    };
    let stdout: Collected;
    let stderr: Collected;
    try {
        // On GraalJS this process blocks while the child runs (no listener runs): it reads the pipes itself.
        stdout = GRAAL ? reader(ends.stdout) : collect(ends.stdout, 'stdout', maxBuffer, overflow);
        stderr = GRAAL ? reader(ends.stderr) : collect(ends.stderr, 'stderr', maxBuffer, overflow);
        jobs.start(job, resolved, args);
    } catch (error: unknown) {
        jobs.discardJob(job);
        throw error;
    }
    if (ends.stdin !== null) {
        // The child reads its input while it runs: a big input waits for room in the pipe.
        if (options.input !== undefined) ends.stdin.write(options.input);
        ends.stdin.end();
    }
    let result: jobs.JobResult;
    if (GRAAL) {
        let streams = [{ state: stdout, stream: ends.stdout, name: 'stdout' as const }, { state: stderr, stream: ends.stderr, name: 'stderr' as const }];
        let readAll = () => {
            for (let { state, stream, name } of streams) readAvailable(state, stream, name, maxBuffer, overflow);
        };
        while (job.result === undefined) {
            readAll();
            // Wait for the child, or for output: a pipe that has some already is read again at once.
            let pipes: number[] = [];
            let ready = false;
            for (let { state, stream } of streams) {
                if (state.ended || stream === null) continue;
                if (stream.pipe.notifyReadable()) pipes.push(stream.pipe.getId()); else ready = true;
            }
            if (!ready) jobs.waitFor(pipes);
        }
        result = job.result;
        for (let output of ends.outputs) output.end();
        readAll();
    } else {
        result = jobs.wait(job)!;
        for (let output of ends.outputs) output.end();
        waitCollected(stdout, stderr);
    }
    return {
        pid: job.id, status: result.signal !== undefined ? null : result.code, signal: result.signal ?? null,
        stdout: stdout.text, stderr: stderr.text, ...(error !== undefined ? { error } : {}),
    };
}

/** An error for a command that failed (Node's exec / execSync). */
function commandFailed(command: string, status: number, stdout: string, stderr: string): Error {
    let err = new Error(`Command failed: ${command}\n${stderr}`);
    Object.assign(err, { code: status, status, stdout, stderr, cmd: command });
    return err;
}

/** Run a command line through `bash -c` and collect its output: `callback(error, stdout, stderr)`. */
export function exec(command: string, options?: SpawnSyncOptions | ((error: Error | null, stdout: string, stderr: string) => void),
    callback?: (error: Error | null, stdout: string, stderr: string) => void): ChildProcess {
    if (typeof options === 'function') { callback = options; options = undefined; }
    let child = spawn(BASH, ['-c', command], { ...(options ?? {}), stdio: 'pipe' });
    let maxBuffer = (options as SpawnSyncOptions | undefined)?.maxBuffer ?? DEFAULT_MAX_BUFFER;
    let error: Error | undefined;
    let overflow = (e: Error) => {
        if (error !== undefined) return;
        error = e;
        child.kill('SIGTERM');
    };
    let stdout = collect(child.stdout, 'stdout', maxBuffer, overflow);
    let stderr = collect(child.stderr, 'stderr', maxBuffer, overflow);
    child.on('close', (code: number | null) => {
        if (callback === undefined) return;
        let status = code ?? 1;
        callback(error ?? (status === 0 ? null : commandFailed(command, status, stdout.text, stderr.text)),
            stdout.text, stderr.text);
    });
    return child;
}

/** Run a command line through `bash -c`, wait for it and return what it wrote; throws if it fails. */
export function execSync(command: string, options: SpawnSyncOptions = {}): string {
    let result = spawnSync(BASH, ['-c', command], { stdio: 'pipe', ...options });
    if (result.error !== undefined) throw result.error;
    let status = result.status ?? signalExitCode(Signal[result.signal as SignalName] ?? 0);
    if (status !== 0) throw commandFailed(command, status, result.stdout, result.stderr);
    return result.stdout;
}

export interface RunOptions {
    /** The TTY to run on (default: the caller's streams). */
    tty?: TTY | TtyHandle;
    /** The working directory (default: the caller's). */
    cwd?: string;
}

/**
 * Run a program (a path, or a name on the PATH) and wait for it, as the shell does: with the caller's streams unless
 * `options.tty` names a TTY. Returns its exit code; throws ENOENT if there is no such program. A CC extension (it
 * was `os.run`): `spawnSync` with `stdio: 'inherit'`, reduced to the exit code.
 */
export function run(program: string, args: string[] = [], options: RunOptions = {}): number {
    let result = spawnSync(program, args, { stdio: options.tty ?? 'inherit', cwd: options.cwd });
    if (result.error !== undefined) throw result.error;
    return result.status ?? signalExitCode(Signal[result.signal as SignalName] ?? 0);
}
