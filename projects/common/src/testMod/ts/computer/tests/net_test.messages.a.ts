// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 2 ("alpha"): unicast and broadcast datagrams, hostname lookup, timeout, ping and rednet to computer 3.
import * as dgram from 'dgram';
import * as dns from 'dns/promises';
import * as rednet from 'rednet';
import fs from 'fs';
import system from 'system';
import asyncMod from 'async';
import { spawnSync } from 'child_process';

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/hostname', 'alpha\n');
(require('/rom/lib/internal/netd') as { start(): void }).start();

interface Heard { message: any; rinfo: dgram.RemoteInfo }

/** Send `message` every half second until a datagram that `accept` takes arrives (at most 30 times). */
function ask(socket: dgram.Socket, message: unknown, port: number, address: string, accept: (m: any) => boolean): Heard {
    return asyncMod.unwrap(new Promise<Heard>((resolve, reject) => {
        let tries = 0;
        let onMessage = (m: any, rinfo: dgram.RemoteInfo) => {
            if (!accept(m)) return;
            clearInterval(timer);
            socket.off('message', onMessage);
            resolve({ message: m, rinfo });
        };
        socket.on('message', onMessage);
        let timer = setInterval(() => {
            if (++tries > 30) {
                clearInterval(timer);
                reject(new Error('no answer to ' + JSON.stringify(message)));
            } else {
                socket.send(message, port, address);
            }
        }, 500);
        socket.send(message, port, address);
    })) as Heard;
}

let socket = dgram.createSocket('udp4');
socket.setBroadcast(true);
asyncMod.unwrap(new Promise<void>((resolve) => socket.bind(6000, resolve)));

// A message to computer 3 is answered from its port 6000, and the modems report how far away it is.
let unicast = ask(socket, 'hello', 6000, '3', (m) => m === 'hello back');
test.eq('3', unicast.rinfo.address);
test.eq(6000, unicast.rinfo.port);
test.assert(typeof unicast.rinfo.distance === 'number' && unicast.rinfo.distance > 0, 'distance: ' + unicast.rinfo.distance);

// A broadcast reaches computer 3 too.
let broadcast = ask(socket, 'who', 6000, dgram.BROADCAST, (m) => m === 'iam');
test.eq('3', broadcast.rinfo.address);

// Hostname lookup through the network, and what happens to a name nobody has.
let found = asyncMod.unwrap(dns.lookup('beta', { timeout: 5 })) as { address: string };
test.eq('3', found.address);
// The game clock: gametests run ticks faster than real time.
let started = system.clock();
let error: any;
try {
    asyncMod.unwrap(dns.lookup('nowhere', { timeout: 1 }));
} catch (e) {
    error = e;
}
test.eq('ENOTFOUND', error?.code, 'an unknown name');
test.assert(system.clock() - started >= 0.9, 'the lookup waits for the timeout');

// ping
let ping = spawnSync('/rom/os/bin/ping', ['-c', '2', 'beta'], { stdio: 'pipe' });
test.eq(0, ping.status, ping.stderr);
test.assert(ping.stdout.indexOf('reply from 3') >= 0 && ping.stdout.indexOf('2 sent, 2 received') >= 0, ping.stdout);
let lost = spawnSync('/rom/os/bin/ping', ['-c', '1', '-W', '1', '99'], { stdio: 'pipe' });
test.eq(1, lost.status, 'nobody answers on computer 99');

// rednet: lookup of a hosted name, a message by hostname and its answer
test.eq(3, rednet.lookup('chat', 'lobby', { timeout: 5 }));
test.eq(true, rednet.send('beta', { n: 1 }, 'p'));
let answer = rednet.receive({ protocol: 'p', timeout: 5 });
test.assert(answer !== null, 'no answer by rednet');
test.eq(3, answer!.sender);
test.eq(2, (answer!.message as { n: number }).n);

export {};
