// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/service/promises.ts — `service/promises`: the calls of `service` that wait for the service manager (start,
// stop, restart, reload), as promises; the others as they are.

import * as manager from '/rom/lang/js/lib/internal/services';
import { validateString } from '/rom/lang/js/lib/internal/validators';

export const register = manager.register;
export const unregister = manager.unregister;
export const list = manager.list;
export const enable = manager.enable;
export const disable = manager.disable;
export const logs = manager.logs;
export const ready = manager.ready;

export function status(name: string): ServiceStatus {
    validateString(name, 'name');
    return manager.status(name);
}

/** A request to the service manager, as a promise. */
function later(name: string, op: 'start' | 'stop' | 'restart' | 'reload'): Promise<void> {
    try {
        validateString(name, 'name');
    } catch (error: unknown) {
        return Promise.reject(error);
    }
    return manager.requestOp(op, name).then(() => undefined);
}

export function start(name: string): Promise<void> {
    return later(name, 'start');
}

export function stop(name: string): Promise<void> {
    return later(name, 'stop');
}

export function restart(name: string): Promise<void> {
    return later(name, 'restart');
}

export function reload(name: string): Promise<void> {
    return later(name, 'reload');
}

export function current(): string | undefined {
    return manager.currentService();
}

// The exports implement the module's public type (types/service.d.ts).
type Exports<T extends ServicePromisesModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/service/promises')>;
