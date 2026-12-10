// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/kernel` — the computer's kernel (Phase 18.1): the process table, sessions and process groups, the TTYs'
// foreground groups, signals and their default actions, Ctrl+C / Ctrl+Z. Meant for ROM library code; the ROM's job
// control (/rom/lib/internal/tty) is built on it, programs use `system`, `process` and `child_process`. Hand-written
// (the Java side is `Kernel` + `KernelAPI`). Only waitChild, waitpid and receive block. pid 0 is
// the root process (the bios and the OS), which cannot be signalled. Every program can require it (Phase 18.3 dropped
// #78): what changes a process is refused with EPERM unless the caller is that process, one of its ancestors or the
// root; setForeground needs the TTY's session; the hooks (handleSignals, endBoot) are the root's.

/** A signal as `kill` takes it: its number or Node's name. */
type KernelSignal = SignalName | number;

interface KernelSpawnOptions {
    /** The command line. */
    argv: readonly string[];
    /** The working directory. */
    cwd: string;
    /**
     * Start a new session (setsid) with `tty` as its controlling terminal (null: none). The process leads it and a
     * process group of its own, which becomes the TTY's foreground; if a running session controls `tty` already, the
     * process joins it as a background group.
     */
    session?: { tty: TtyHandle | null };
    /** A process group of its own. */
    group?: boolean;
    /** Join this process group. */
    pgid?: number;
    /** Started in the background (a shell's `cmd &`); default: as the calling process. */
    background?: boolean;
}

interface KernelSignalInfo {
    name: SignalName;
    number: number;
    /** What a shell prints for a process it ended ("Terminated"). */
    message: string;
    /** Whether process.on() can listen to it (all but SIGKILL and SIGSTOP). */
    catchable: boolean;
}

/** How a child process changed (GraalJS: `reap`, `waitChild`). */
interface KernelChildStatus {
    pid: number;
    state: 'exited' | 'stopped' | 'continued';
    /** The exit code ('exited'). */
    code: number;
    /** The signal that ended it ('exited'), if one did. */
    signal?: SignalName;
}

/**
 * A standard stream of a process to start: the caller's ('inherit', the default), none ('ignore'), a TTY, a native
 * pipe (its read end for stdin, its write end for stdout and stderr) or a file.
 */
type KernelStreamOption =
    | 'inherit'
    | 'ignore'
    | TtyHandle
    | PipeHandle
    | { file: string; mode?: 'read' | 'write' | 'append'; maxSize?: number };

/** A standard stream of the calling process (`stdio()`). */
type KernelStream =
    | { tty: TtyHandle }
    | { pipe: PipeHandle }
    | { file: string; mode: 'read' | 'write' | 'append'; maxSize?: number }
    | { ignore: true };

/** What a created process runs: the kernel picks the runtime of its language from the program (path, first line). */
interface KernelStartOptions {
    /** The program's absolute path. A JS program's exported main(args, cwd) gets `argv.slice(2)`. */
    program: string;
    /** Its command line (default: as it was created). */
    argv?: readonly string[];
    /** Its working directory (default: as it was created). */
    cwd?: string;
    /** Its environment variables (default: the caller's). */
    env?: Record<string, string>;
    stdin?: KernelStreamOption;
    stdout?: KernelStreamOption;
    stderr?: KernelStreamOption;
    /** Data for a runtime of the caller's language (`startInfo().data`); other runtimes ignore it. */
    data?: unknown;
}

/** What the calling process was started with (`startInfo()`). */
interface KernelStartInfo {
    program: string;
    argv: string[];
    cwd: string;
    env: Record<string, string>;
    data: unknown;
}

interface KernelModule {
    /** Whether the process catches `signal`. */
    catches(pid: number, signal: KernelSignal): boolean;
    /**
     * Create a process as a child of the calling process (not started: not listed, cannot be signalled). Returns what
     * it is (its pid, group, session, controlling TTY).
     */
    spawn(options: KernelSpawnOptions): ProcessInfo;
    /**
     * Start the created process: it is in the table from now on and runs `options.program` in the runtime of its
     * language. Throws `ESRCH` (no such process waiting to start), `EPERM`, `ENOEXEC` (a shebang that names no
     * language; the process is discarded) or `EAGAIN` (too many processes).
     */
    start(pid: number, options: KernelStartOptions): boolean;
    /** The calling process (0: the root). */
    self(): number;
    /** The process has ended: out of the table. Returns the id of the TTY this released (no process uses it), or -1. */
    exit(pid: number): number;
    /** A frozen snapshot of a running process, or undefined. */
    info(pid: number): ProcessInfo | undefined;
    /** Every running process (the root included), in pid order. */
    list(): ProcessInfo[];
    /** The pids of the running processes, in order. */
    pids(): number[];
    pgid(pid: number): number | undefined;
    isStopped(pid: number): boolean;
    /** Whether it runs in the background; undefined for a pid the kernel does not know (it ended). */
    isBackground(pid: number): boolean | undefined;
    setCwd(pid: number, cwd: string): void;
    setArgv(pid: number, argv: readonly string[]): void;
    setService(pid: number, name: string | undefined): void;
    setBackground(pid: number, background: boolean): void;
    /** Whether the process listens to `signal` (process.on), which then replaces the default action. */
    catchSignal(pid: number, signal: KernelSignal, caught: boolean): void;
    /**
     * Send a signal: its listeners run if the process has some, else its default action — SIGSTOP /
     * SIGTSTP stop the process, SIGCONT continues it, the others end it (exit code 128 + the number; the calling
     * process is unwound by the error). Returns whether there was such a running process.
     */
    kill(pid: number, signal: KernelSignal): boolean;
    /** Send a signal to every process of the group (the calling process last). Returns whether there was one. */
    killGroup(pgid: number, signal: KernelSignal): boolean;
    /** The foreground process group of the TTY, or undefined if no session controls it. */
    foreground(tty: number): number | undefined;
    setForeground(tty: number, pgid: number): void;
    /** Whether a running process has the TTY as its controlling terminal. */
    inUse(tty: number): boolean;
    /** Whether what is typed on the TTY reaches the process (only its foreground group's do). */
    acceptsInput(tty: number, pid: number): boolean;
    /** From now on Ctrl+C / Ctrl+Z on a TTY are SIGINT / SIGTSTP for its foreground group (the OS's init). */
    handleSignals(): void;
    /**
     * The OS is up (the root's). Until then the root's work has a longer time budget (loading the ROM on a
     * cold server may take longer than a program may run without yielding).
     */
    endBoot(): void;
    /** The signals, by number. */
    signals(): KernelSignalInfo[];

    // A process (a context of its own, Phase 18.5) talks to its children through the kernel.

    /** The calling process's pid. */
    pid(): number;
    /** What the calling process was started with; undefined for the root. */
    startInfo(): KernelStartInfo | undefined;
    /** The calling process's standard streams and controlling TTY. */
    stdio(): { stdin: KernelStream; stdout: KernelStream; stderr: KernelStream; tty: TtyHandle | null };
    /** The state changes of the calling process's children since the last call (the `cc:child` event says when). */
    reap(): KernelChildStatus[];
    /**
     * Block until a child changed (its statuses), one of the native pipes `pipes` became readable (`[]`; ask with
     * `notifyReadable` first), or a signal ran a listener (`null`).
     */
    waitChild(pipes?: number[]): KernelChildStatus[] | null;
    /** Block until the child `pid` ended. */
    waitpid(pid: number): { code: number; signal?: SignalName };
    /** Send a structured clone of `data` to the process `pid` (its `cc:message` event says when). */
    send(pid: number, data: unknown): void;
    /** The next message, waiting for one. */
    receive(): { from: number; data: unknown };
    /** The next message, or null. */
    tryReceive(): { from: number; data: unknown } | null;
    /**
     * Ask the process `pid` (one the caller may control) to end: SIGTERM now, SIGKILL after `graceMs` if it is still
     * running then — sent by the kernel, so also after the caller ended. Returns whether there was such a process.
     */
    terminate(pid: number, graceMs: number): boolean;
}

/** GraalJS's hooks of the ROM into its runtime: a process's end, its signals, its uncaught errors. */
interface InternalProcessModule {
    setHooks(hooks: {
        /** The process ends with `code` (undefined: its natural end): run the 'exit' listeners, return the final code. */
        exit?: (code: number | undefined) => number;
        /** A signal it catches. */
        signal?: (name: SignalName, number: number) => void;
        /** An uncaught error: report it (the process then ends with code 1; the root goes on). */
        uncaught?: (error: unknown) => void;
    }): void;
    /** End the process now with `code` (Node's process.exit). */
    exit(code: number | undefined): never;
    /** Report `error` as uncaught. */
    fail(error: unknown): void;
}

declare module "internal/process" { const process: InternalProcessModule; export = process; }

/** Meant for ROM library code (`/rom/lib`); programs use the public modules. */
declare function require(id: "internal/kernel"): KernelModule;
declare module "internal/kernel" { const kernel: KernelModule; export = kernel; }
