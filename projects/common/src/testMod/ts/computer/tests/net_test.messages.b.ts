// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 3 ("beta"): the other end of net_test.messages.a.
import * as dgram from 'dgram';
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';
import fs from 'fs';

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/hostname', 'beta\n');
(require('/rom/lang/js/lib/internal/netd') as { start(): void }).start();

let socket = dgram.createSocket('udp4');
socket.on('message', (message, rinfo) => {
    if (message === 'hello') socket.send('hello back', rinfo.port, rinfo.address);
    else if (message === 'who') socket.send('iam', rinfo.port, rinfo.address);
});
socket.bind(6000);

rednet.host('chat', 'lobby');
rednet.on('message', (m) => {
    if (m.protocol === 'p') void rednetPromises.send(m.sender, { n: (m.message as { n: number }).n + 1 }, 'p');
});

export {};
