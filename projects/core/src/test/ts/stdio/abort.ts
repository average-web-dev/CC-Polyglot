// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// DOMException, Event, EventTarget, AbortController / AbortSignal and the `signal` option of timers/promises (#67,
// 17.7). Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import { spawnSync } from 'child_process';
import tp from 'timers/promises';

const eq = prelude.eq, throws = prelude.throws, matches = prelude.matches;

async function rejection(promise: Promise<unknown>): Promise<any> {
    try {
        await promise;
    } catch (e) {
        return e;
    }
    assert(false, 'expected a rejection');
}

// ── DOMException ──
let exception = new DOMException('boom', 'AbortError');
eq(exception instanceof Error, true);
eq(exception instanceof DOMException, true);
eq(exception.name, 'AbortError');
eq(exception.message, 'boom');
eq(exception.code, 20);
eq(Object.keys(exception).length, 0, 'name and message are not enumerable');
eq(new DOMException().name, 'Error');
eq(new DOMException().message, '');
eq(new DOMException('m', 'NotAKnownName').code, 0);
eq(new DOMException('m', { name: 'DataCloneError', cause: 7 }).code, 25);
eq((new DOMException('m', { cause: 7 }) as any).cause, 7);
eq(DOMException.ABORT_ERR, 20);
eq((exception as any).ABORT_ERR, 20);
eq(String(exception), 'AbortError: boom');
eq(typeof exception.stack, 'string');

// ── Event ──
let event = new Event('ping', { cancelable: true });
eq(event.type, 'ping');
eq(event.cancelable, true);
eq(event.bubbles, false);
eq(event.defaultPrevented, false);
eq(event.target, null);
eq(event.isTrusted, false);
eq(event.eventPhase, Event.NONE);
eq(typeof event.timeStamp, 'number');
event.preventDefault();
eq(event.defaultPrevented, true);
let plain = new Event('x');
plain.preventDefault();
eq(plain.defaultPrevented, false, 'only cancelable events can be cancelled');
throws(function () { (Event as any)(); });
throws(function () { new (Event as any)(); });
let custom = new CustomEvent('c', { detail: { n: 1 } });
eq(custom.detail.n, 1);
eq(custom instanceof Event, true);
eq(new CustomEvent('d').detail, null);

// ── EventTarget ──
let target = new EventTarget();
let log: string[] = [];
function a(e: Event): void { log.push('a:' + e.type + ':' + (e.target === target) + ':' + (e.currentTarget === target) + ':' + e.eventPhase); }
function b(): void { log.push('b'); }
target.addEventListener('t', a);
target.addEventListener('t', b);
target.addEventListener('t', a);
eq(target.dispatchEvent(new Event('t')), true);
eq(log.join(), 'a:t:true:true:2,b', 'the same listener is added once, in registration order');
eq(new Event('t').target, null);
log = [];
target.removeEventListener('t', a);
target.dispatchEvent(new Event('t'));
eq(log.join(), 'b');
target.dispatchEvent(new Event('other'));
eq(log.join(), 'b', 'only listeners of that type');

log = [];
let once = new EventTarget();
once.addEventListener('t', function () { log.push('once'); }, { once: true });
once.dispatchEvent(new Event('t'));
once.dispatchEvent(new Event('t'));
eq(log.join(), 'once');

log = [];
let handler = new EventTarget();
let object = { handleEvent(e: Event) { log.push('object:' + (this === object) + ':' + e.type); } };
handler.addEventListener('t', object);
handler.dispatchEvent(new Event('t'));
eq(log.join(), 'object:true:t', 'listener objects get handleEvent');
handler.addEventListener('t', null);
throws(function () { handler.addEventListener('t', 5 as any); }, 'ERR_INVALID_ARG_TYPE');
throws(function () { (handler as any).addEventListener('t'); });

// capture is part of a listener's identity
log = [];
let capture = new EventTarget();
capture.addEventListener('t', b, true);
capture.addEventListener('t', b, false);
capture.dispatchEvent(new Event('t'));
eq(log.length, 2);
capture.removeEventListener('t', b, true);
capture.dispatchEvent(new Event('t'));
eq(log.length, 3);

// stopImmediatePropagation, adding and removing during dispatch
log = [];
let order = new EventTarget();
order.addEventListener('t', function (e) { log.push('1'); e.stopImmediatePropagation(); });
order.addEventListener('t', function () { log.push('2'); });
order.dispatchEvent(new Event('t'));
eq(log.join(), '1');
log = [];
let mutate = new EventTarget();
function later(): void { log.push('later'); }
function removed(): void { log.push('removed'); }
mutate.addEventListener('t', function () { mutate.addEventListener('t', later); mutate.removeEventListener('t', removed); log.push('first'); });
mutate.addEventListener('t', removed);
mutate.dispatchEvent(new Event('t'));
eq(log.join(), 'first', 'listeners added during a dispatch wait, removed ones do not run');
mutate.dispatchEvent(new Event('t'));
eq(log.join(), 'first,first,later');

// cancelable
let cancel = new EventTarget();
cancel.addEventListener('t', function (e) { e.preventDefault(); });
eq(cancel.dispatchEvent(new Event('t', { cancelable: true })), false);
eq(cancel.dispatchEvent(new Event('t')), true);

// a listener that throws does not stop the dispatch; the error is uncaught (thrown from a microtask) and ends the
// program that dispatched
fs.mkdirSync('/tmp', { recursive: true });
fs.writeFileSync('/tmp/dispatch.js', `
let thrower = new EventTarget();
thrower.addEventListener('t', function () { throw new Error('listener failed'); });
thrower.addEventListener('t', function () { console.log('ran'); });
thrower.dispatchEvent(new Event('t'));
console.log('dispatched');`);
let dispatcher = spawnSync('/tmp/dispatch.js', [], { stdio: 'pipe' });
eq(dispatcher.stdout, 'ran\ndispatched\n', 'the other listeners and the dispatcher ran');
eq(dispatcher.status, 1, 'the error ended the program');
matches(dispatcher.stderr, /listener failed/);

// the same event cannot be dispatched twice at once
let reentrant = new EventTarget();
let reentrantError: any = null;
reentrant.addEventListener('t', function (e) {
    try { reentrant.dispatchEvent(e); } catch (error) { reentrantError = error; }
});
reentrant.dispatchEvent(new Event('t'));
eq(reentrantError.name, 'InvalidStateError');

// ── AbortController / AbortSignal ──
let controller = new AbortController();
let signal = controller.signal;
eq(signal.aborted, false);
eq(signal.reason, undefined);
eq(controller.signal, signal);
signal.throwIfAborted();
let aborts = 0;
signal.addEventListener('abort', function (e) { aborts++; eq(e.type, 'abort'); eq(e.target, signal); });
let onabort = 0;
signal.onabort = function () { onabort++; };
controller.abort();
controller.abort();
eq(aborts, 1, 'abort fires once');
eq(onabort, 1);
eq(signal.aborted, true);
eq(signal.reason instanceof DOMException && signal.reason.name, 'AbortError', 'the default reason');
eq(throws(function () { signal.throwIfAborted(); }), signal.reason, 'throwIfAborted throws the reason');
throws(function () { new AbortSignal(); });

let reason = new Error('mine');
let withReason = new AbortController();
withReason.abort(reason);
eq(withReason.signal.reason, reason);
let falsy = new AbortController();
falsy.abort(0);
eq(falsy.signal.reason, 0, 'any reason but undefined is kept');

let already = AbortSignal.abort();
eq(already.aborted, true);
eq(already.reason.name, 'AbortError');
eq(AbortSignal.abort('why').reason, 'why');
let late = 0;
already.addEventListener('abort', function () { late++; });
eq(late, 0, 'no event for a signal that is already aborted');

// the signal option of addEventListener
let bySignal = new AbortController();
let removedBySignal = 0;
let tgt = new EventTarget();
tgt.addEventListener('t', function () { removedBySignal++; }, { signal: bySignal.signal });
tgt.dispatchEvent(new Event('t'));
bySignal.abort();
tgt.dispatchEvent(new Event('t'));
eq(removedBySignal, 1);
tgt.addEventListener('t', function () { removedBySignal++; }, { signal: bySignal.signal });
tgt.dispatchEvent(new Event('t'));
eq(removedBySignal, 1, 'an aborted signal adds nothing');

// AbortSignal.timeout fires after the given time with a TimeoutError
let timeout = AbortSignal.timeout(100);
eq(timeout.aborted, false);
await tp.setTimeout(250);
eq(timeout.aborted, true);
eq(timeout.reason.name, 'TimeoutError');
eq(timeout.reason.code, 23);
throws(function () { AbortSignal.timeout(-1); });
throws(function () { AbortSignal.timeout('x' as any); });

// AbortSignal.any
let first = new AbortController(), second = new AbortController();
let anySignal = AbortSignal.any([first.signal, second.signal]);
eq(anySignal.aborted, false);
let anyAborts = 0;
anySignal.addEventListener('abort', function () { anyAborts++; });
second.abort('second');
eq(anySignal.aborted, true);
eq(anySignal.reason, 'second');
first.abort('first');
eq(anyAborts, 1);
eq(anySignal.reason, 'second', 'the first reason wins');
eq(AbortSignal.any([AbortSignal.abort('pre'), new AbortController().signal]).reason, 'pre', 'an aborted source');
eq(AbortSignal.any([]).aborted, false);
throws(function () { AbortSignal.any([1] as any); });
throws(function () { AbortSignal.any(5 as any); });

// ── timers/promises with a signal ──
let ac = new AbortController();
let started = Date.now();
let pending = tp.setTimeout(10000, 'never', { signal: ac.signal });
setTimeout(function () { ac.abort('stop'); }, 100);
let error = (await rejection(pending));
eq(error.name, 'AbortError');
eq(error.code, 'ABORT_ERR');
eq(error.cause, 'stop', 'the cause is the signal reason');
assert(Date.now() - started < 5000, 'the wait ended early');

error = (await rejection(tp.setTimeout(10, undefined, { signal: AbortSignal.abort('pre') })));
eq(error.code, 'ABORT_ERR', 'an aborted signal rejects at once');
eq(error.cause, 'pre');
error = (await rejection(tp.setImmediate('x', { signal: AbortSignal.abort() })));
eq(error.code, 'ABORT_ERR');
eq((await tp.setTimeout(20, 'fine', { signal: new AbortController().signal })), 'fine', 'a signal that never aborts changes nothing');
error = (await rejection(tp.setTimeout(10, undefined, { signal: {} as any })));
eq(error.code, 'ERR_INVALID_ARG_TYPE');

let ticks = new AbortController();
let iterations = 0;
let iterating = (async function () {
    for await (const _ of tp.setInterval(50, 'tick', { signal: ticks.signal })) {
        iterations++;
        if (iterations === 2) ticks.abort();
    }
})();
error = (await rejection(iterating));
eq(error.code, 'ABORT_ERR', 'an interval throws AbortError');
eq(iterations, 2);

let timeoutSignal = AbortSignal.timeout(100);
error = (await rejection(tp.scheduler.wait(10000, { signal: timeoutSignal })));
eq(error.code, 'ABORT_ERR');
eq(error.cause.name, 'TimeoutError', 'scheduler.wait takes a signal too');

// ── review fixes ──
// AbortSignal.any: the dependent is already aborted when a listener of the source runs
let source = new AbortController();
let dependent = AbortSignal.any([source.signal]);
let seenByListener: boolean[] = [];
source.signal.addEventListener('abort', function () { seenByListener.push(dependent.aborted); });
source.abort('r');
eq(seenByListener.join(), 'true', 'the dependent is marked before any listener runs');
eq(dependent.reason, 'r');
let chained = AbortSignal.any([AbortSignal.any([new AbortController().signal, source.signal])]);
eq(chained.aborted, true, 'a chain of any() of an aborted source');

// timeout: invalid values, and delays beyond the timers' range
eq(throws(function () { AbortSignal.timeout(-1); }, 'ERR_OUT_OF_RANGE') instanceof RangeError, true);
eq(throws(function () { AbortSignal.timeout(1.5); }, 'ERR_OUT_OF_RANGE') instanceof RangeError, true);
throws(function () { AbortSignal.timeout('x' as any); }, 'ERR_INVALID_ARG_TYPE');
let farAway = AbortSignal.timeout(3e9);
await tp.setTimeout(200);
eq(farAway.aborted, false, 'a delay beyond 2^31-1 ms does not fire at once');
