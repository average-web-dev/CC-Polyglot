// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/system.ts — `system`: the computer. Everything of the native module `internal/system` (id, label, clock,
// time, sleep, shutdown, timers, …), plus the running programs (#60):
//
//   system.on('redstone', () => …)            the computer's event bus (#62): every native event (EventMap) …
//   system.emit('my_event', …)                … and events of your own (CustomEventMap), delivered synchronously
//   system.formatTime(system.time())          the time of day as "6:30 PM" (or "18:30")
//   system.processes()                        every running program (ProcessInfo: pid, ppid, argv, cwd, tty, …)
//   system.process(pid)                       one of them, or undefined
//   system.on('processStart', (p) => …)       a program started
//   system.on('processEnd', (p, code) => …)   a program ended
//   Signal.SIGTERM / SIGINT / SIGKILL / …     the signals (15, 2, 9, …) for process.kill() / child.kill()
//
// The bus is the native `internal/events`: a listener belongs to the thread that added it and goes away with its program;
// `emit` calls the listeners at once (Node semantics), and those of the calling thread may block. `processStart` /
// `processEnd` are the bus events `process_start` / `process_end` under friendlier names. The process table itself is internal/tty's; it is loaded on first use, so the bios
// can use `system` before the ROM's job control exists.

import native from 'internal/system';
import bus from 'internal/events';
import { validateFunction, validateInteger } from '/rom/lib/internal/validators';
import { busName } from '/rom/lib/internal/event_names';
import { ERR_INVALID_ARG_TYPE } from '/rom/lib/internal/errors';
import type * as Jobs from '/rom/lib/internal/tty';

export const startTimer = native.startTimer;
export const cancelTimer = native.cancelTimer;
export const setAlarm = native.setAlarm;
export const cancelAlarm = native.cancelAlarm;
export const shutdown = native.shutdown;
export const reboot = native.reboot;
export const getComputerID = native.getComputerID;
export const computerID = native.computerID;
export const getComputerLabel = native.getComputerLabel;
export const computerLabel = native.computerLabel;
export const setComputerLabel = native.setComputerLabel;
export const getHost = native.getHost;
export const clock = native.clock;
export const time = native.time;
export const day = native.day;
export const epoch = native.epoch;
export const sleep = native.sleep;
const yield_ = native.yield;
export { yield_ as yield };

/**
 * A time of day (hours 0–24, as system.time() returns it; default: now) as "6:30 PM", or with `hour12` false as
 * "18:30" (CraftOS's textutils.formatTime).
 */
export function formatTime(time: number = native.time(), hour12 = true): string {
    if (typeof time !== 'number' || !isFinite(time)) throw new ERR_INVALID_ARG_TYPE('time', 'number', time);
    let minutes = Math.floor(((time % 24) + 24) % 24 * 60);
    let h = Math.floor(minutes / 60);
    let m = String(minutes % 60).padStart(2, '0');
    if (!hour12) return `${h}:${m}`;
    return `${h % 12 === 0 ? 12 : h % 12}:${m} ${h < 12 ? 'AM' : 'PM'}`;
}

function jobs(): typeof Jobs {
    return require('/rom/lib/internal/tty') as typeof Jobs;
}

export function processes(): ProcessInfo[] {
    let table = jobs();
    return table.processes().map(table.infoOf);
}

export function process(pid: number): ProcessInfo | undefined {
    validateInteger(pid, 'pid');
    let table = jobs();
    let job = table.processOf(pid);
    return job === undefined ? undefined : table.infoOf(job);
}

/** The signals, by name, with their numbers on Linux (a constant group like Dye): process.kill(pid, Signal.SIGKILL). */
export const Signal = Object.freeze({
    SIGHUP: 1, SIGINT: 2, SIGQUIT: 3, SIGKILL: 9, SIGUSR1: 10, SIGUSR2: 12, SIGPIPE: 13, SIGTERM: 15, SIGCONT: 18,
    SIGSTOP: 19, SIGTSTP: 20,
} as const);
export type Signal = typeof Signal[keyof typeof Signal];

type BusListener = (...args: any[]) => void;

export function on(event: string, listener: BusListener): SystemModule {
    let name = busName(event);
    validateFunction(listener, 'listener');
    bus.on(name, listener);
    return module.exports as SystemModule;
}

export function once(event: string, listener: BusListener): SystemModule {
    let name = busName(event);
    validateFunction(listener, 'listener');
    bus.once(name, listener);
    return module.exports as SystemModule;
}

export function off(event: string, listener: BusListener): SystemModule {
    let name = busName(event);
    validateFunction(listener, 'listener');
    bus.off(name, listener);
    return module.exports as SystemModule;
}

export function listenerCount(event: string): number {
    return bus.listenerCount(busName(event));
}

// The native emit (a JS function, so that the listeners it calls may block) rejects native events; the wrapper only
// maps the friendly names, so the listeners of the calling thread still may block.
export const emit = ((event: string, ...args: unknown[]) => (bus.emit as (...a: unknown[]) => boolean)(busName(event), ...args)) as typeof bus.emit;

// The exports implement the module's public type (types/system.d.ts).
type Exports<T extends SystemModule> = T;
type _Exports = Exports<typeof import('/rom/lib/system')>;
