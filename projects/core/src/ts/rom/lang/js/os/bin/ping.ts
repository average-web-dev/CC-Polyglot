// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// ping [-c count] [-W seconds] <host|id> — send echo requests (port 7) to a computer and print the round trip times.
// `host` is a computer id or a hostname (see `dns`). Exit codes: 0 a reply came, 1 none did, 2 wrong usage.

import dns from 'dns/promises';
import { createSocket } from '/rom/lang/js/lib/dgram';
import { ECHO_PORT } from '/rom/lang/js/lib/internal/net';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'ping',
    description: 'Send echo requests (port 7) to a computer and print the round trip times. Exit code 0 if a reply '
        + 'came, 1 if none did.',
    options: {
        count: { short: 'c', type: 'integer', min: 1, default: 4, description: 'How many requests' },
        wait: { short: 'W', type: 'number', placeholder: 'seconds', default: 2, description: 'How long to wait for a reply',
            validate: (n: number) => n > 0 || 'must be positive' },
    },
    positionals: [{ name: 'host', required: true, placeholder: 'host|id', description: 'A computer id or a hostname',
        complete: () => [] }],
    examples: ['ping -c 2 gate', 'ping 12'],
});

const INTERVAL_MS = 1000;

export async function main(argv: string[]): Promise<void> {
    let args = command.parse(argv);
    let count = args.get('count') as number;
    let wait = args.get('wait') as number;
    let target: string = args.positionals.host;

    let id: string;
    try {
        id = (await dns.lookup(target)).address;
    } catch (error: any) {
        return fail('ping', `${target}: ${error?.code === 'ENOTFOUND' ? 'Name or computer not known' : error?.message}`);
    }

    console.log(`PING ${target} (${id})`);
    let socket = createSocket('udp4');
    socket.on('error', () => { /* reported as a lost reply */ });
    await new Promise<void>((resolve) => socket.bind(0, resolve));

    let received = 0;
    let times: number[] = [];
    for (let seq = 1; seq <= count; seq++) {
        let sent = Date.now();
        let reply = new Promise<boolean>((resolve) => {
            let timer = setTimeout(() => resolve(false), wait * 1000);
            let onMessage = (msg: any) => {
                if (msg?.ping !== seq) return;
                clearTimeout(timer);
                socket.off('message', onMessage);
                resolve(true);
            };
            socket.on('message', onMessage);
        });
        socket.send({ ping: seq }, ECHO_PORT, id, () => { /* a lost request is a lost reply */ });
        if (await reply) {
            let time = Date.now() - sent;
            received++;
            times.push(time);
            console.log(`reply from ${id}: seq=${seq} time=${time} ms`);
        } else {
            console.log(`no reply from ${id}: seq=${seq}`);
        }
        if (seq < count) await new Promise((resolve) => setTimeout(resolve, INTERVAL_MS));
    }
    socket.close();

    let loss = Math.round((count - received) * 100 / count);
    console.log(`--- ${target} ping statistics ---`);
    console.log(`${count} sent, ${received} received, ${loss}% loss`);
    if (received > 0) {
        console.log(`round trip min/avg/max = ${Math.min(...times)}/${Math.round(times.reduce((a, b) => a + b, 0) / received)}/${Math.max(...times)} ms`);
    } else {
        process.exitCode = 1;
    }
}
