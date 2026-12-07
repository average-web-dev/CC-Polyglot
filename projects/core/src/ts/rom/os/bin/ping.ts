// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// ping [-c count] [-W seconds] <host|id> — send echo requests (port 7) to a computer and print the round trip times.
// `host` is a computer id or a hostname (see `dns`). Exit codes: 0 a reply came, 1 none did, 2 wrong usage.

import dns from 'dns/promises';
import { createSocket } from '/rom/lib/dgram';
import { ECHO_PORT } from '/rom/lib/internal/net';
import { fail, parseCount, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: ping [-c count] [-W seconds] <host|id>';
const INTERVAL_MS = 1000;

export async function main(args: string[]): Promise<void> {
    if (wantsHelp(args, USAGE)) return;
    let count = 4;
    let wait = 2;
    let target: string | undefined;
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        if (arg === '-c' || arg === '-W') {
            let value = arg === '-c' ? parseCount(args[++i]) : Number(args[++i]);
            if (value === undefined || !(value > 0)) return usageError(USAGE, `${arg} needs a positive number`, 'ping');
            if (arg === '-c') count = value; else wait = value;
        } else if (arg.startsWith('-') && arg.length > 1) {
            return usageError(USAGE, `unknown option ${arg}`, 'ping');
        } else if (target === undefined) {
            target = arg;
        } else {
            return usageError(USAGE, 'too many arguments', 'ping');
        }
    }
    if (target === undefined) return usageError(USAGE);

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
