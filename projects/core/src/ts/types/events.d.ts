// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `events` — Node's events module (ROM module /rom/lang/js/lib/events): the EventEmitter class, which is also the module
// itself, with Node's helpers as static members. The computer's event bus is `system.on` / `system.emit`.

declare module "events" {
    type Listener = (...args: any[]) => void;

    /** Anything with Node's `on` / `off` (or `removeListener`) pair. */
    interface EmitterLike {
        on(event: string | symbol, listener: Listener): unknown;
        off?(event: string | symbol, listener: Listener): unknown;
        removeListener?(event: string | symbol, listener: Listener): unknown;
    }

    /** An AbortSignal-like object (`aborted`, `reason`, `addEventListener('abort', …)`). */
    interface AbortSignalLike {
        readonly aborted: boolean;
        readonly reason?: unknown;
        addEventListener?(type: 'abort', listener: () => void, options?: { once?: boolean }): void;
        removeEventListener?(type: 'abort', listener: () => void): void;
    }

    interface StaticEventEmitterOptions {
        /** Stops waiting (an AbortError) when it aborts. */
        signal?: AbortSignalLike;
    }

    /**
     * Node's EventEmitter: listeners run synchronously in the emitting thread, in registration order (so they may
     * block when the code calling `emit` may). Emitting 'error' without a listener throws it.
     */
    class EventEmitter {
        constructor();
        on(event: string | symbol, listener: Listener): this;
        addListener(event: string | symbol, listener: Listener): this;
        prependListener(event: string | symbol, listener: Listener): this;
        once(event: string | symbol, listener: Listener): this;
        prependOnceListener(event: string | symbol, listener: Listener): this;
        off(event: string | symbol, listener: Listener): this;
        removeListener(event: string | symbol, listener: Listener): this;
        removeAllListeners(event?: string | symbol): this;
        emit(event: string | symbol, ...args: any[]): boolean;
        listenerCount(event: string | symbol): number;
        listeners(event: string | symbol): Listener[];
        eventNames(): (string | symbol)[];
        /** There is no leak warning; the limit is only stored. */
        setMaxListeners(n: number): this;
        getMaxListeners(): number;

        /** The default of getMaxListeners() for emitters without their own limit (10). */
        static defaultMaxListeners: number;
    }

    namespace EventEmitter {
        export { EventEmitter };
        /** Listeners of this symbol see every 'error' first, without handling it. */
        export const errorMonitor: unique symbol;
        /**
         * The arguments of the next `event`; rejects with the error if 'error' is emitted first (unless `event` is
         * 'error'), or with an AbortError when `options.signal` aborts.
         */
        export function once(emitter: EmitterLike, event: string | symbol, options?: StaticEventEmitterOptions): Promise<any[]>;
        /**
         * Every `event` from now on, as the array of its arguments (queued while not consumed), until the loop is
         * left; 'error' or an abort makes the iteration throw.
         */
        export function on(emitter: EmitterLike, event: string | symbol, options?: StaticEventEmitterOptions): AsyncIterableIterator<any[]>;
        export function getEventListeners(emitter: EventEmitter, event: string | symbol): Listener[];
        export function getMaxListeners(emitter: EventEmitter): number;
        /** Set the limit of `emitters`, or with none, `defaultMaxListeners`. */
        export function setMaxListeners(n?: number, ...emitters: EventEmitter[]): void;
        /** @deprecated Use `emitter.listenerCount(event)`. */
        export function listenerCount(emitter: EventEmitter, event: string | symbol): number;
    }

    export = EventEmitter;
}

declare function require(id: "events"): typeof import("events");
