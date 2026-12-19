// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/rednet.ts — message-style networking over modems (M5, #70), in CC: Tweaked's wire format (20.7).
//
//   rednet.on('message', (m) => …)          every message that nobody `receive`s: { sender, message, protocol, distance }
//   rednet.host('chat', 'lobby')            answer lookups for a protocol
//
// Sending, receiving and lookups wait for the network: they are in `rednet/promises` (`send`, `broadcast`, `receive`,
// `lookup`). Messages are plain values (strings, numbers, arrays, objects, `Uint8Array`). Messages that arrive before the
// first rednet call of a program are not kept.

import * as core from '/rom/lib/internal/rednet';
import type { Message } from '/rom/lib/internal/rednet';
import { validateFunction, validateOneOf } from '/rom/lib/internal/validators';
// The module itself (its namespace), which the listener functions return.
import self from 'rednet';

export { CHANNEL_BROADCAST, CHANNEL_REPEAT, MAX_ID_CHANNELS } from '/rom/lib/internal/rednet';
export const host = core.host;
export const unhost = core.unhost;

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
