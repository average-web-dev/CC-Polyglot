// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/system/promises.ts — `system/promises`: the native `internal/system/promises` (sleep, timers, … as
// promises) plus the process table of `system`, and `emit` of its event bus (from `internal/events/promises`: it calls
// every listener without letting it block and returns a settled promise). Adding and removing listeners never blocks,
// so `on` / `once` / `off` are only in `system`.

import native from 'internal/system/promises';
import bus from 'internal/events/promises';
import * as system from '/rom/lang/js/lib/system';
import { busName } from '/rom/lang/js/lib/internal/event_names';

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
export const getEngine = native.getEngine;
export const setEngine = native.setEngine;
export const getHost = native.getHost;
export const clock = native.clock;
export const time = native.time;
export const day = native.day;
export const epoch = native.epoch;
export const sleep = native.sleep;
const yield_ = native.yield;
export { yield_ as yield };

export const emit = ((event: string, ...args: unknown[]) => (bus.emit as (...a: unknown[]) => Promise<boolean>)(busName(event), ...args)) as typeof bus.emit;

export function processes(): Promise<ProcessInfo[]> {
    return Promise.resolve().then(() => system.processes());
}

export function process(pid: number): Promise<ProcessInfo | undefined> {
    return Promise.resolve().then(() => system.process(pid));
}

// The exports implement the module's public type (types/system.d.ts).
type Exports<T extends SystemModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/system/promises')>;
