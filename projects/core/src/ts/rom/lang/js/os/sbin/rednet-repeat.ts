// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// rednet-repeat — the program of the service `rednet-repeat` (unit /rom/services/rednet-repeat.json): a repeater.
// Every datagram heard on a modem (dgram, rednet, dns, ping, chat) is sent again on all modems, up to the datagram's
// hop count (`socket.setTTL`, default 8), so computers out of each other's range talk through it. Each datagram is passed
// on once. GPS datagrams carry no hops: a repeater would falsify their distances. Exit code 1 without a modem.

import peripheral from 'peripheral';
import { modems, openChannel, relay } from '/rom/lang/js/lib/internal/net';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'rednet-repeat',
    description: 'The program of the service rednet-repeat: send every datagram heard on a modem again on all modems, '
        + 'up to its hop count. Run it with `systemctl start rednet-repeat`.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    let { ids, failed } = openChannel();
    for (let { id, message } of failed) console.error(`rednet-repeat: ${id}: ${message}`);
    if (ids.length === 0) return fail('rednet-repeat', modems().length === 0 ? 'no modem' : 'no modem could open the channel');
    relay();
    peripheral.on('attach', () => setImmediate(openChannel));
    console.log(`repeating on ${ids.join(', ')}`);
}
