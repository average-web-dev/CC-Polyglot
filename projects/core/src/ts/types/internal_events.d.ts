// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The engine's event bus of a process (`internal/events`, defined by GraalJS's runtime.js), which the ROM's `system`
// module wraps. Hand-written since Phase 18.7c (Rhino's generated EventsAPI left with it).

/**
 * The engine's event bus: native events (EventMap) arrive from the computer, events of your own (CustomEventMap) are
 * delivered synchronously by `emit`, and the engine's own task queues.
 */
interface EventsAPI {
    /** Register a listener invoked every time event is fired. */
    on<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): void;
    on<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): void;
    on(event: string, listener: (...args: any[]) => void): void;
    /** Register a listener invoked the next time event is fired, then removed. */
    once<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): void;
    once<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): void;
    once(event: string, listener: (...args: any[]) => void): void;
    /** Remove a previously registered listener for event. */
    off<E extends keyof EventMap>(event: E, listener: (...args: EventMap[E]) => void): void;
    off<E extends keyof CustomEventMap>(event: E, listener: (...args: CustomEventMap[E]) => void): void;
    off(event: string, listener: (...args: any[]) => void): void;
    /** The number of listeners currently registered for event. */
    listenerCount(event: string): number;
    /** Call every listener of event synchronously, in registration order, with args, like Node's EventEmitter.emit. */
    emit<E extends keyof CustomEventMap>(event: E, ...args: CustomEventMap[E]): boolean;
    emit<E extends string>(event: E extends keyof EventMap | keyof CustomEventMap ? never : E, ...args: any[]): boolean;
    /** Schedule a callback to run after the current operation completes, before the next event is handled. */
    queueMicrotask(callback: () => void): void;
    /** Schedule a callback to run on the next tick of the event loop. */
    setImmediate(callback: () => void): number;
    /** Cancel a callback scheduled with setImmediate. */
    clearImmediate(id: number): void;
}

/** `internal/events` whose `emit` returns a settled promise instead of throwing. */
interface EventsAPIPromises extends Omit<EventsAPI, 'emit'> {
    /** Call every listener of event synchronously; a promise of whether it had listeners. */
    emit<E extends keyof CustomEventMap>(event: E, ...args: CustomEventMap[E]): Promise<boolean>;
    emit<E extends string>(event: E extends keyof EventMap | keyof CustomEventMap ? never : E, ...args: any[]): Promise<boolean>;
}

/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/events"): EventsAPI;
declare module "internal/events" { const events: EventsAPI; export = events; }
declare function require(id: "internal/events/promises"): EventsAPIPromises;
declare module "internal/events/promises" { const eventsPromises: EventsAPIPromises; export = eventsPromises; }
