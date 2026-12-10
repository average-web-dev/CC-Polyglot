// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `child_process` — run programs as children (ROM module /rom/lang/js/lib/child_process), and `run`.

/** The reading end of a pipe (a piped child's stdout / stderr): Node's Readable, as strings. */
interface PipeReadable extends ReadableInput {
    readonly fd: number;
    readonly isTTY: false;
    readonly readable: true;
    /** null until someone reads, true while flowing, false once paused. */
    readonly readableFlowing: boolean | null;
    /** The writer closed the pipe and everything was read. */
    readonly readableEnded: boolean;
    pause(): this;
    resume(): this;
    isPaused(): boolean;
    setEncoding(encoding?: string): this;
    ref(): this;
    unref(): this;
    /** Wait until data is available and return it, or `undefined` at the end (CC extension). */
    readSync(): string | undefined;
    destroy(): this;
    on(event: "data", listener: (chunk: string) => void): this;
    on(event: "end" | "close", listener: () => void): this;
    on(event: string, listener: (...args: any[]) => void): this;
    once(event: string, listener: (...args: any[]) => void): this;
    off(event: string, listener: (...args: any[]) => void): this;
    removeListener(event: string, listener: (...args: any[]) => void): this;
    removeAllListeners(event?: string): this;
    emit(event: string, ...args: any[]): boolean;
    listenerCount(event: string): number;
}

/**
 * The writing end of a pipe (a piped child's stdin): Node's Writable. A pipe has a capacity (the server's
 * `pipe_capacity`): above it write() returns false and 'drain' follows once the reader caught up; synchronous code
 * writing to a full pipe waits, async code buffers on up to four times the capacity (then 'error' ENOBUFS).
 */
interface PipeWritable extends Writable {
    readonly fd: number;
    readonly isTTY: false;
    readonly writable: boolean;
    readonly writableEnded: boolean;
    /** Close the pipe: the reader sees the end of input once it read what was written. */
    end(chunk?: string | Uint8Array | (() => void), encoding?: string | (() => void), callback?: () => void): this;
    destroy(): this;
    on(event: "finish" | "close" | "drain", listener: () => void): this;
    on(event: "error", listener: (error: Error) => void): this;
    on(event: string, listener: (...args: any[]) => void): this;
    once(event: string, listener: (...args: any[]) => void): this;
    off(event: string, listener: (...args: any[]) => void): this;
    removeListener(event: string, listener: (...args: any[]) => void): this;
    removeAllListeners(event?: string): this;
    emit(event: string, ...args: any[]): boolean;
    listenerCount(event: string): number;
}

/**
 * Where one of a child's streams goes: 'pipe' (a fresh native pipe; the parent gets the other end), 'inherit' (the
 * parent's), 'ignore' (no input / output dropped), or a stream (another child's stdout, a pipe's end).
 */
type StdioEntry = "pipe" | "inherit" | "ignore" | null | undefined | PipeReadable | Writable;

/**
 * A child's stdin/stdout/stderr: one StdioEntry for all three, an array of three, or a TTY (CC extension: a console or
 * a monitor; unless it is the parent's controlling TTY the child leads a new session there).
 */
type StdioOption = "pipe" | "inherit" | "ignore" | TTY | TtyHandle | StdioEntry[];

interface SpawnOptions {
    /** The child's working directory (default: the parent's). */
    cwd?: string;
    /** The child's streams (default 'pipe' for spawn/exec/execSync, 'inherit' for spawnSync). */
    stdio?: StdioOption;
    /** Run the child in a session of its own, without a controlling TTY (no signals from the parent's TTY). */
    detached?: boolean;
    /** Environment variables for the child (and its children), over the parent's. */
    env?: Record<string, string>;
}

interface SpawnSyncOptions extends SpawnOptions {
    /** What the child reads on a piped stdin (spawnSync, execSync); its stdin ends after it. */
    input?: string | Uint8Array;
    /**
     * The most characters collected from a piped stdout or stderr (spawnSync, execSync, exec; default 1 MiB, as in
     * Node). Beyond it the child is killed (SIGTERM) and the error is ERR_CHILD_PROCESS_STDIO_MAXBUFFER.
     */
    maxBuffer?: number;
}

/**
 * A running (or finished) child program. Events: 'exit' and 'close' with (code, signal): code null and signal set
 * when a signal ended it.
 */
interface ChildProcess {
    readonly pid: number;
    /** The child's controlling TTY, or null (pipes only, detached). */
    readonly tty: TTY | null;
    /** For a piped stdin: write to the child (null otherwise). */
    readonly stdin: PipeWritable | null;
    /** For a piped stdout / stderr: what the child writes (null otherwise). */
    readonly stdout: PipeReadable | null;
    readonly stderr: PipeReadable | null;
    exitCode: number | null;
    signalCode: string | null;
    killed: boolean;
    /** Send the child a signal (default 'SIGTERM'), as process.kill(child.pid, signal). False if it already exited. */
    kill(signal?: Signal | SignalName): boolean;
    on(event: "exit" | "close", listener: (code: number | null, signal: string | null) => void): this;
    on(event: string, listener: (...args: any[]) => void): this;
    once(event: string, listener: (...args: any[]) => void): this;
    off(event: string, listener: (...args: any[]) => void): this;
    emit(event: string, ...args: any[]): boolean;
}

interface SpawnSyncResult {
    pid: number;
    /** The exit code, or null if the program could not be started or a signal ended it. */
    status: number | null;
    signal: string | null;
    /** What the child wrote (a piped stdout / stderr; '' otherwise). */
    stdout: string;
    stderr: string;
    /** Why the program could not be started (ENOENT). */
    error?: Error;
}

interface ChildProcessModule {
    /** Start a program (a path, or a name on the PATH) and return at once. */
    spawn(program: string, args?: string[], options?: SpawnOptions): ChildProcess;
    /** Run a program and wait for it (by default on the caller's TTY, in its foreground). */
    spawnSync(program: string, args?: string[], options?: SpawnSyncOptions): SpawnSyncResult;
    /** Run a command line through `bash -c` and collect its output. */
    exec(command: string, callback?: (error: Error | null, stdout: string, stderr: string) => void): ChildProcess;
    exec(command: string, options: SpawnSyncOptions, callback?: (error: Error | null, stdout: string, stderr: string) => void): ChildProcess;
    /** Run a command line through `bash -c`, wait and return what it wrote; throws if it fails. */
    execSync(command: string, options?: SpawnSyncOptions): string;
    /**
     * Run a program and wait for it, as the shell does (with the caller's streams unless `options.tty` names a TTY);
     * returns its exit code, throws ENOENT if there is none. A CC extension (`spawnSync`, reduced to the exit code).
     */
    run(program: string, args?: string[], options?: RunOptions): number;
    ChildProcess: { readonly prototype: ChildProcess };
}

interface RunOptions {
    /** The TTY to run on (default: the caller's streams). */
    tty?: TTY | TtyHandle;
    /** The working directory (default: the caller's). */
    cwd?: string;
}

declare function require(id: "child_process"): ChildProcessModule;
declare function require(id: "node:child_process"): ChildProcessModule;
declare module "child_process" { const childProcess: ChildProcessModule; export = childProcess; }
declare module "node:child_process" { const childProcess: ChildProcessModule; export = childProcess; }
