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

export function main(): void {
    let { ids, failed } = openChannel();
    for (let { id, message } of failed) console.error(`rednet-repeat: ${id}: ${message}`);
    if (ids.length === 0) return fail('rednet-repeat', modems().length === 0 ? 'no modem' : 'no modem could open the channel');
    relay();
    peripheral.on('attach', () => setImmediate(openChannel));
    console.log(`repeating on ${ids.join(', ')}`);
}
