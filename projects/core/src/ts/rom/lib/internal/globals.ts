// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/globals.ts — install the Node-style globals: `process`, `console`, the timer functions
// (`setTimeout`, `clearTimeout`, `setInterval`, `clearInterval`, `setImmediate`, `clearImmediate`, see /rom/lib/timers)
// and `queueMicrotask`.
//
// Required by the bios (and the test bioses) as the very first thing: loading `process` registers the terminal
// driver's input listeners (internal/tty), which must belong to the root thread and run before any other listener.
// Like in Node, the globals are writable, configurable and not enumerable; `require('process')`,
// `require('console')` and `require('timers')` return the same objects.
//
// `console` and the web-standard globals (`TextEncoder`, `URL`, `fetch`, `WebSocket`, …) are installed lazily: each is an accessor
// that loads its module on first use and then replaces itself with a plain value, so booting does not pay for them.

import proc from 'process';
import * as timers from '/rom/lib/timers';
import events from 'internal/events';
import kernel from 'internal/kernel';
import { validateFunction } from '/rom/lib/internal/validators';

function define(name: string, value: unknown): void {
    Object.defineProperty(globalThis, name, { value, writable: true, configurable: true, enumerable: false });
}

define('process', proc);
define('setTimeout', timers.setTimeout);
define('clearTimeout', timers.clearTimeout);
define('setInterval', timers.setInterval);
define('clearInterval', timers.clearInterval);
define('setImmediate', timers.setImmediate);
define('clearImmediate', timers.clearImmediate);
/** Define `target[name]` as an accessor that runs `load` on first read (or becomes the assigned value on a write). */
function lazy(target: object, name: string, load: () => unknown, ownProperties = false, enumerable = false): void {
    Object.defineProperty(target, name, {
        configurable: true,
        enumerable,
        get() {
            let value = load();
            Object.defineProperty(target, name, { value, writable: true, configurable: true, enumerable });
            return value;
        },
        set(this: unknown, value: unknown) {
            // Assigning to an instance (`u8.toHex = f`) must not replace the prototype's method for every instance.
            let receiver = ownProperties && this !== target && typeof this === 'object' && this !== null ? this : target;
            Object.defineProperty(receiver, name, { value, writable: true, configurable: true, enumerable });
        },
    });
}

/** Install the exports `names` of the ROM module `id` as lazy globals. */
function lazyGlobals<M extends object>(load: () => M, names: (keyof M & string)[]): void {
    for (let name of names) lazy(globalThis, name, () => load()[name]);
}

// console (with util's inspect) on first use: a program that does not log starts without it (Phase 18.6c).
lazy(globalThis, 'console', () => require('console'));
lazyGlobals(() => require('/rom/lib/internal/dom') as typeof import('/rom/lib/internal/dom'),
    ['DOMException', 'Event', 'CustomEvent', 'EventTarget', 'AbortController', 'AbortSignal']);
lazyGlobals(() => require('/rom/lib/internal/encoding') as typeof import('/rom/lib/internal/encoding'),
    ['TextEncoder', 'TextDecoder', 'atob', 'btoa']);
lazyGlobals(() => require('/rom/lib/internal/url') as typeof import('/rom/lib/internal/url'),
    ['URL', 'URLSearchParams']);
lazyGlobals(() => require('/rom/lib/internal/structured_clone') as typeof import('/rom/lib/internal/structured_clone'),
    ['structuredClone']);
// Processes share no objects (Phase 18): system.emit hands listeners of another program a structured clone of the
// arguments (the kernel decides who gets a copy; the module is loaded on the first such event).
// On GraalJS every process has a context of its own: the host clones them (Phase 18.5).
if (kernel.engine() === 'rhino') kernel.setCloner((args) => (require('/rom/lib/internal/structured_clone') as
    typeof import('/rom/lib/internal/structured_clone')).structuredClone(args));
lazyGlobals(() => require('/rom/lib/internal/fetch') as typeof import('/rom/lib/internal/fetch'),
    ['fetch', 'Request', 'Response', 'Headers']);
lazyGlobals(() => require('/rom/lib/internal/websocket') as typeof import('/rom/lib/internal/websocket'),
    ['WebSocket', 'MessageEvent', 'CloseEvent']);
lazyGlobals(() => require('/rom/lib/internal/audio') as typeof import('/rom/lib/internal/audio'),
    ['Audio', 'MediaError']);

// ES2026 `Uint8Array` base64 / hex, unless the engine has them natively.
{
    const encoding = () => require('/rom/lib/internal/encoding') as typeof import('/rom/lib/internal/encoding');
    for (let name of ['fromBase64', 'fromHex'] as const) {
        if (typeof (Uint8Array as any)[name] !== 'function') lazy(Uint8Array, name, () => encoding().uint8ArrayStatics[name]);
    }
    for (let name of ['toBase64', 'toHex', 'setFromBase64', 'setFromHex'] as const) {
        if (typeof (Uint8Array.prototype as any)[name] !== 'function') {
            lazy(Uint8Array.prototype, name, () => encoding().uint8ArrayMethods[name], true);
        }
    }
}

define('queueMicrotask', function queueMicrotask(callback: () => void): void {
    validateFunction(callback, 'callback');
    // A plain function: the engine enters it with continuations (a native callback such as a promise's resolve
    // function could not be).
    events.queueMicrotask(function () { callback(); });
});
