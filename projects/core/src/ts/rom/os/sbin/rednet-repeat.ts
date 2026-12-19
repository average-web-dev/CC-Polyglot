// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// rednet-repeat — the program of the service `rednet-repeat` (unit /rom/services/rednet-repeat.json): a repeater.
// Every datagram heard on a modem (dgram, dns, ping, chat) is sent again on all modems, up to the datagram's hop count
// (`socket.setTTL`, default 8), and every rednet message as CC's `repeat` does (on CHANNEL_REPEAT and its recipient's
// channel), so computers out of each other's range talk through it, CraftOS computers too. Each is passed on once. GPS
// is not: a repeater would falsify its distances. Exit code 1 without a modem.

import peripheral from 'peripheral';
import { modems, openChannel, relay } from '/rom/lib/internal/net';
import { relay as relayRednet } from '/rom/lib/internal/rednet';
import { defineCommand } from 'util';
import { fail } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'rednet-repeat',
    description: 'The program of the service rednet-repeat: send every datagram and rednet message heard on a modem '
        + 'again on all modems (datagrams up to their hop count). Run it with `systemctl start rednet-repeat`.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    let { ids, failed } = openChannel();
    for (let { id, message } of failed) console.error(`rednet-repeat: ${id}: ${message}`);
    if (ids.length === 0) return fail('rednet-repeat', modems().length === 0 ? 'no modem' : 'no modem could open the channel');
    relay();
    relayRednet();
    peripheral.on('attach', () => setImmediate(openChannel));
    console.log(`repeating on ${ids.join(', ')}`);
}
