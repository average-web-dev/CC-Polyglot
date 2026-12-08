// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/rednet.ts — message-style networking over `dgram` (M5, #70); not wire-compatible with CC: Tweaked's rednet.
//
//   rednet.send(12, 'hello', 'chat')                      to a computer (an id or a hostname); returns whether it went out
//   rednet.broadcast('anyone?')                           to every computer in range
//   const m = rednet.receive({ protocol: 'chat', timeout: 5 })     { sender, message, protocol, distance } or null
//   rednet.on('message', (m) => …)                        instead of receive: every message that nobody waits for
//   rednet.host('chat', 'lobby'); rednet.lookup('chat', 'lobby')   // 12
//
// The blocking calls wait for the result; `rednet/promises` has them as promises. Messages are plain values (strings,
// numbers, arrays, objects, `Uint8Array`). Messages that arrive before the first rednet call of a program are not kept.

import { unwrap } from 'async';
import * as core from '/rom/lib/internal/rednet';
import type { Message, ReceiveOptions } from '/rom/lib/internal/rednet';
import { validateFunction, validateOneOf } from '/rom/lib/internal/validators';
// The module itself (its exports object on Rhino, its namespace on GraalJS), which the listener functions return.
import self from 'rednet';

export const host = core.host;
export const unhost = core.unhost;

export function send(target: number | string, message: unknown, protocol?: string): boolean {
    return unwrap(core.send(target, message, protocol)) as boolean;
}

export function broadcast(message: unknown, protocol?: string): boolean {
    return unwrap(core.broadcast(message, protocol)) as boolean;
}

export function receive(options?: ReceiveOptions): Message | null {
    return unwrap(core.receive(options)) as Message | null;
}

export function lookup(protocol: string, name: string, options?: { timeout?: number }): number | undefined;
export function lookup(protocol: string, name?: undefined, options?: { timeout?: number }): number[];
export function lookup(protocol: string, name?: string, options?: { timeout?: number }): number | number[] | undefined {
    return unwrap(core.lookup(protocol, name as string, options)) as number | number[] | undefined;
}

export function on(event: 'message', listener: (message: Message) => void): typeof import('/rom/lib/rednet') {
    validateOneOf(event, 'event', ['message']);
    validateFunction(listener, 'listener');
    core.events().on(event, listener);
    core.refresh();
    return self;
}

export function off(event: 'message', listener: (message: Message) => void): typeof import('/rom/lib/rednet') {
    validateOneOf(event, 'event', ['message']);
    core.events().off(event, listener);
    core.refresh();
    return self;
}
