// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// rednet-repeat — the program of the service `rednet-repeat` (unit /rom/services/rednet-repeat.json): a repeater.
// Every datagram heard on a modem (dgram, rednet, dns, ping, chat) is sent again on all modems, up to the datagram's
// hop count (`socket.setTTL`, default 8), so computers out of each other's range talk through it. Each datagram is passed
// on once. GPS datagrams carry no hops: a repeater would falsify their distances. Exit code 1 without a modem.

import peripheral from 'peripheral';
import { modems, openChannel, relay } from '/rom/lib/internal/net';
import { fail } from '/rom/lib/internal/program';
import loop from 'internal/loop';

export function main(): void {
    if (modems().length === 0) return fail('rednet-repeat', 'no modem');
    relay();
    peripheral.on('attach', () => openChannel());
    // The listeners are no work in the eyes of the event loop: keep the service alive.
    loop.handle();
    console.log(`repeating on ${modems().join(', ')}`);
}
