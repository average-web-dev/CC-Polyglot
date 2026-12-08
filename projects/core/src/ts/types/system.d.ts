// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `system` — the computer (ROM module /rom/lib/system): everything of the native `internal/system` (id, label, clock,
// time, sleep, shutdown, timers, …) plus its running programs (#60).

/** A running program, as system.processes() reports it (a snapshot). */
interface ProcessInfo {
    /** Its id (process.pid); 0 is the root process (the bios and OS). */
    readonly pid: number;
    /** The pid of the program that started it (0: the OS). */
    readonly ppid: number;
    /** Its process group: signalled together (a shell runs each command in one; Ctrl+C reaches the foreground one). */
    readonly pgid: number;
    /** Its session (a shell's, a service's, a program's on another TTY). */
    readonly sid: number;
    /** Its arguments (process.argv): ['bash', '/rom/os/bin/ls.js', …]. */
    readonly argv: readonly string[];
    /** Its working directory. */
    readonly cwd: string;
    /** The native id of its controlling TTY, or null (a service, a detached program, the OS). */
    readonly tty: number | null;
    /** 'stopped' after SIGSTOP / SIGTSTP (Ctrl+Z), until SIGCONT. */
    readonly state: "running" | "stopped";
    /** The service it runs as, if it is one. */
    readonly service?: string;
    /** When it started, in milliseconds since the epoch. */
    readonly startTime: number;
}

/**
 * The signals for process.kill() / child.kill() / kill, by name, with their numbers on Linux (a constant group like
 * Dye): `process.kill(pid, Signal.SIGKILL)`. A program a signal ends exits with 128 + its number. A program may listen
 * to all but SIGKILL and SIGSTOP (process.on('SIGTERM', …)), which replaces the default action.
 */
interface SignalMap {
    /** Hangup (a service's reload): ends the program, "Hangup". */
    readonly SIGHUP: 1;
    /** Interrupt (Ctrl+C): ends the program (exit code 130); the shell reports nothing. */
    readonly SIGINT: 2;
    /** Quit: ends the program, "Quit". */
    readonly SIGQUIT: 3;
    /** Kill: ends it at once (exit code 137, "Killed"); cannot be caught, process.on('exit') listeners do not run. */
    readonly SIGKILL: 9;
    readonly SIGUSR1: 10;
    readonly SIGUSR2: 12;
    /** Broken pipe: the program wrote to a pipe whose reader has ended (`yes | head`); ends it, the shell reports nothing. */
    readonly SIGPIPE: 13;
    /** Terminate (the default of kill): exit code 143, "Terminated". */
    readonly SIGTERM: 15;
    /** Continue a stopped program. */
    readonly SIGCONT: 18;
    /** Stop the program until SIGCONT; cannot be caught. */
    readonly SIGSTOP: 19;
    /** Stop request (Ctrl+Z): stops the program unless it listens. */
    readonly SIGTSTP: 20;
}

/** A signal number (one of the Signal values), like a numeric enum. */
type Signal = SignalMap[keyof SignalMap];
/** A signal's name, as Node uses it ('SIGTERM'). */
type SignalName = keyof SignalMap;

/** The events of the `system` module: a program started, or ended with an exit code. */
interface SystemEventMap {
    processStart: [process: ProcessInfo];
    processEnd: [process: ProcessInfo, code: number];
}

interface SystemModule extends SystemAPI {
    /** The signals: Signal.SIGTERM (15), Signal.SIGINT (2), Signal.SIGKILL (9), …. */
    readonly Signal: SignalMap;
    /**
     * The world's day and time of day (system.day(), system.time()) as a Date in UTC: day 1 is 1970-01-01, so
     * `getUTCHours()` / `getUTCMinutes()` read the game clock and `toISOString().slice(11, 16)` is "18:30". The local
     * getters and `toLocaleTimeString()` use the server's time zone (Rhino has no Intl; their options are ignored).
     * Its time is `system.epoch('ingame')` less one day, as that epoch counts day 1 from 1970-01-02.
     */
    gameDate(): Date;
    /** The running programs, by pid (the root process, pid 0, first). */
    processes(): ProcessInfo[];
    /** The running program with `pid`, or undefined. */
    process(pid: number): ProcessInfo | undefined;
    /**
     * Listen to an event of the computer's event bus: a native event (`'redstone'`, `'timer'`, `'peripheral'`, …;
     * see EventMap), one of your own (CustomEventMap), or a program starting (`'processStart'`) or ending
     * (`'processEnd'`, with the exit code). The listener belongs to the calling thread and goes away with it.
     */
    on<K extends keyof SystemEventMap>(event: K, listener: (...args: SystemEventMap[K]) => void): SystemModule;
    on<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): SystemModule;
    on<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): SystemModule;
    on(event: string, listener: (...args: any[]) => void): SystemModule;
    /** Like `on`, for the next time only. */
    once<K extends keyof SystemEventMap>(event: K, listener: (...args: SystemEventMap[K]) => void): SystemModule;
    once<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): SystemModule;
    once<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): SystemModule;
    once(event: string, listener: (...args: any[]) => void): SystemModule;
    /** Remove a listener added with `on` / `once`. */
    off<K extends keyof SystemEventMap>(event: K, listener: (...args: SystemEventMap[K]) => void): SystemModule;
    off<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): SystemModule;
    off<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): SystemModule;
    off(event: string, listener: (...args: any[]) => void): SystemModule;
    /** The number of listeners of `event`. */
    listenerCount(event: keyof SystemEventMap | keyof EventMap | keyof CustomEventMap | (string & {})): number;
    /**
     * Call every listener of an event of your own synchronously, in registration order (Node's
     * `EventEmitter.emit`); returns whether it had listeners. Native events (EventMap) are fired by the computer
     * alone (`ERR_RESERVED_EVENT`). Listeners of the calling thread run as part of the caller and may block; an error
     * they throw is thrown from `emit`. Listeners of the calling program get the arguments themselves; listeners of
     * other programs get a structured clone (as `postMessage` does: changing it does not reach the emitter, frozen
     * objects arrive unfrozen), and a value that cannot be cloned (a function) throws a `DataCloneError` before any
     * listener runs.
     */
    emit: EventsAPI['emit'];
}

interface SystemModulePromises extends SystemAPIPromises {
    /** `system.emit` without letting the listeners block: a settled promise of whether it had listeners. */
    emit: EventsAPIPromises['emit'];
    processes(): Promise<ProcessInfo[]>;
    process(pid: number): Promise<ProcessInfo | undefined>;
}

interface CustomEventMap {
    /** A program started (emitted by the ROM's job control; system.on('processStart') is the same). */
    process_start: [process: ProcessInfo];
    /** A program ended with an exit code. */
    process_end: [process: ProcessInfo, code: number];
}

declare function require(id: "system"): SystemModule;
declare function require(id: "system/promises"): SystemModulePromises;
declare module "system" { const system: SystemModule; export = system; }
declare module "system/promises" { const systemPromises: SystemModulePromises; export = systemPromises; }

// The native module behind `system` (SystemAPI); ROM-internal, programs use `system`.
