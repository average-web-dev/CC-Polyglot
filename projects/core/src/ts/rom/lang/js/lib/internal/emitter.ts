// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/emitter.ts — a plain JS EventEmitter, Node's `events.EventEmitter`: the public module `events`
// (/rom/lang/js/lib/events) is this class plus Node's helpers, and the ROM's Node-style objects (readline interfaces, …) extend
// it. The computer's event bus is something else: `system.on` (#62).
//
// Listeners run synchronously in the emitting thread, in registration order. emit() uses a plain loop, so listeners
// may call blocking APIs when emit() itself was called from code that can block (see #38).

import { ERR_UNHANDLED_ERROR } from '/rom/lang/js/lib/internal/errors';
import { validateFunction } from '/rom/lang/js/lib/internal/validators';

type Listener = (...args: any[]) => void;

/** Listeners of this symbol see every 'error' before the 'error' listeners do, without handling it (Node). */
export const errorMonitor: unique symbol = Symbol('events.errorMonitor');

/** One registration; `once` registrations are removed before their listener runs. */
interface Entry { fn: Listener; once: boolean; }

type EventTable = Record<string | symbol, Entry[] | undefined>;

function checkListener(listener: unknown): void {
    validateFunction(listener, 'listener');
}

/** A non-enumerable own property, so the emitter's state does not show up in util.inspect & co. */
function hide(self: object, name: string, value: unknown): void {
    Object.defineProperty(self, name, { value, writable: true, configurable: true });
}

/** The listeners by event, created on first use (also for objects that did not run the constructor). */
function table(self: EventEmitter): EventTable {
    let state = self as unknown as { __events?: EventTable };
    if (state.__events === undefined) hide(self, '__events', Object.create(null));
    return state.__events!;
}

function add<T extends EventEmitter>(self: T, event: string | symbol, fn: Listener, once: boolean, prepend: boolean): T {
    checkListener(fn);
    let events = table(self);
    // Like Node: 'newListener' is emitted before the listener is added.
    if (events['newListener'] !== undefined) self.emit('newListener', event, fn);
    let list = events[event] ?? (events[event] = []);
    let entry: Entry = { fn, once };
    if (prepend) list.unshift(entry); else list.push(entry);
    return self;
}

export class EventEmitter {
    constructor() {
        table(this);
    }

    on(event: string | symbol, listener: Listener): this { return add(this, event, listener, false, false); }
    prependListener(event: string | symbol, listener: Listener): this { return add(this, event, listener, false, true); }
    once(event: string | symbol, listener: Listener): this { return add(this, event, listener, true, false); }
    prependOnceListener(event: string | symbol, listener: Listener): this { return add(this, event, listener, true, true); }

    off(event: string | symbol, listener: Listener): this {
        checkListener(listener);
        let events = table(this);
        let list = events[event];
        if (list === undefined) return this;
        // Remove the most recently added registration, as Node does.
        for (let i = list.length - 1; i >= 0; i--) {
            if (list[i].fn === listener) {
                list.splice(i, 1);
                if (list.length === 0) delete events[event];
                if (events['removeListener'] !== undefined) this.emit('removeListener', event, listener);
                break;
            }
        }
        return this;
    }

    removeAllListeners(event?: string | symbol): this {
        if (event === undefined) hide(this, '__events', Object.create(null));
        else delete table(this)[event];
        return this;
    }

    emit(event: string | symbol, ...args: any[]): boolean {
        if (event === 'error' && table(this)[errorMonitor] !== undefined) this.emit(errorMonitor, ...args);
        let list = table(this)[event];
        if (list === undefined || list.length === 0) {
            if (event === 'error') {
                let err = args[0];
                if (err instanceof Error) throw err;
                throw new ERR_UNHANDLED_ERROR(err);
            }
            return false;
        }
        // Iterate over a snapshot, so listeners added or removed while emitting take effect from the next emit.
        for (const entry of list.slice()) {
            if (entry.once) {
                let index = list.indexOf(entry);
                if (index < 0) continue; // already removed by an earlier listener
                list.splice(index, 1);
            }
            entry.fn.apply(this, args);
        }
        return true;
    }

    listenerCount(event: string | symbol): number {
        return table(this)[event]?.length ?? 0;
    }

    listeners(event: string | symbol): Listener[] {
        return (table(this)[event] ?? []).map((entry) => entry.fn);
    }

    eventNames(): (string | symbol)[] {
        let events = table(this);
        return [...Object.keys(events), ...Object.getOwnPropertySymbols(events)];
    }

    // There is no listener-leak warning, so the limit is only stored.
    setMaxListeners(n: number): this {
        hide(this, '__maxListeners', n);
        return this;
    }

    getMaxListeners(): number {
        let n = (this as unknown as { __maxListeners?: number }).__maxListeners;
        if (typeof n === 'number') return n;
        // events.defaultMaxListeners, once the public module has added it.
        let defaultMax = (EventEmitter as unknown as { defaultMaxListeners?: unknown }).defaultMaxListeners;
        return typeof defaultMax === 'number' ? defaultMax : 10;
    }
}

// Aliases are the same functions, as in Node.
export interface EventEmitter {
    addListener: EventEmitter['on'];
    removeListener: EventEmitter['off'];
}
EventEmitter.prototype.addListener = EventEmitter.prototype.on;
EventEmitter.prototype.removeListener = EventEmitter.prototype.off;
