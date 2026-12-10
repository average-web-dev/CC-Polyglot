// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/service.ts — `service`: programs as systemd-like services (#68), for programs and installers. `systemctl`
// is the command line around it.
//
//   service.register({ name: 'beacon', exec: ['/beacon.js'], restart: 'on-failure' })   // /etc/services/beacon.json
//   service.start('beacon'); service.status('beacon').state                             // 'running'
//   service.list(); service.logs('beacon', 10)                                          // /var/log/beacon.log
//
// In a program that runs as a service:
//
//   service.on('stop', () => save())         // SIGTERM: runs the listeners, then the service ends
//   service.on('reload', () => readConfig()) // SIGHUP (systemctl reload); without a listener reload fails
//   service.ready()                          // a unit of type 'notify' is up now (units `after` it start)
//
// The blocking calls (start, stop, restart, reload) wait for the service manager; `service/promises` has them as
// promises, for async code.

import * as manager from '/rom/lang/js/lib/internal/services';
import * as jobs from '/rom/lang/js/lib/internal/tty';
import { validateFunction, validateOneOf, validateString } from '/rom/lang/js/lib/internal/validators';
// The module itself (its namespace), which the listener functions return.
import self from 'service';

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

export function start(name: string): void {
    validateString(name, 'name');
    manager.start(name);
}

export function stop(name: string): void {
    validateString(name, 'name');
    manager.stop(name);
}

export function restart(name: string): void {
    validateString(name, 'name');
    manager.restart(name);
}

export function reload(name: string): void {
    validateString(name, 'name');
    manager.reload(name);
}

/** The name of the service the calling program runs as, or undefined. */
export function current(): string | undefined {
    return manager.currentService();
}

const EVENTS = ['start', 'stop', 'reload'] as const;
type ServiceEvent = typeof EVENTS[number];
type ServiceListener = () => unknown;

/** The 'stop' listeners of each job, and the SIGTERM handler that runs them. */
const stopListeners = new WeakMap<jobs.Job, ServiceListener[]>();

function isThenable(value: unknown): value is PromiseLike<unknown> {
    return value !== null && typeof value === 'object' && typeof (value as { then?: unknown }).then === 'function';
}

/** SIGTERM of a program with 'stop' listeners: run them (waiting for the promises they return), then end. */
function onTerminate(): void {
    let listeners = (stopListeners.get(jobs.current()) ?? []).slice();
    let pending: PromiseLike<unknown>[] = [];
    for (let listener of listeners) {
        let result = listener();
        if (isThenable(result)) pending.push(result);
    }
    if (pending.length === 0) process.exit();
    Promise.all(pending).then(() => process.exit(), (error: unknown) => {
        process.exitCode = 1;
        process.stderr.write(jobs.formatError('<service stop>', error) + '\n');
        process.exit();
    });
}

/**
 * Listen to the service's lifecycle: 'start' (soon, if the program runs as a service), 'stop' (SIGTERM; after the
 * listeners ran, and the promises they returned settled, the program ends) and 'reload' (SIGHUP).
 */
export function on(event: ServiceEvent, listener: ServiceListener): ServiceModule {
    validateOneOf(event, 'event', EVENTS);
    validateFunction(listener, 'listener');
    if (event === 'reload') {
        process.on('SIGHUP', listener);
    } else if (event === 'stop') {
        let job = jobs.current();
        let listeners = stopListeners.get(job);
        if (listeners === undefined) {
            stopListeners.set(job, listeners = []);
            process.on('SIGTERM', onTerminate);
        }
        listeners.push(listener);
    } else if (manager.currentService() !== undefined) {
        setImmediate(listener);
    }
    return self;
}

export function off(event: ServiceEvent, listener: ServiceListener): ServiceModule {
    validateOneOf(event, 'event', EVENTS);
    if (event === 'reload') {
        process.off('SIGHUP', listener);
    } else if (event === 'stop') {
        let job = jobs.current();
        let listeners = stopListeners.get(job) ?? [];
        let index = listeners.lastIndexOf(listener);
        if (index >= 0) listeners.splice(index, 1);
        if (listeners.length === 0 && stopListeners.delete(job)) process.off('SIGTERM', onTerminate);
    }
    return self;
}

// The exports implement the module's public type (types/service.d.ts).
type Exports<T extends ServiceModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/service')>;
