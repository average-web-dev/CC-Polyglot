// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 2, on its own wired network: reaches computer 3 (on another one) only through the repeater, computer 4.
import * as dgram from 'dgram';
import asyncMod from 'async';

(require('/rom/lib/internal/netd') as { start(): void }).start();

let socket = dgram.createSocket('udp4');
asyncMod.unwrap(new Promise<void>((resolve) => socket.bind(5000, resolve)));

// Datagrams that repeaters may not pass on (ttl 0) go nowhere: the networks are apart.
socket.setTTL(0);
for (let i = 0; i < 6; i++) {
    socket.send('direct', 5000, '3');
    asyncMod.unwrap(new Promise((resolve) => setTimeout(resolve, 200)));
}

// The same through the repeater: asked until computer 3 answers with everything it has heard.
socket.setTTL(8);
let heard = asyncMod.unwrap(new Promise<string[]>((resolve, reject) => {
    let tries = 0;
    socket.on('message', (message: any, rinfo: dgram.RemoteInfo) => {
        if (rinfo.address === '3' && Array.isArray(message)) resolve(message);
    });
    let timer = setInterval(() => {
        if (++tries > 40) {
            clearInterval(timer);
            reject(new Error('computer 3 did not answer through the repeater'));
        } else {
            socket.send('relayed', 5000, '3');
        }
    }, 500);
})) as string[];
test.assert(heard.indexOf('relayed') >= 0, 'the relayed message arrived');
test.eq(-1, heard.indexOf('direct'), 'a datagram without hops stays on its network');

export {};
