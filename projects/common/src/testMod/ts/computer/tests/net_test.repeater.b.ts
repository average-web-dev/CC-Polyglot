// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 5, on the other wired network: collects what it hears and tells whoever asks with 'relayed'.
import * as dgram from 'dgram';

(require('/rom/lang/js/lib/internal/netd') as { start(): void }).start();

let heard: string[] = [];
let socket = dgram.createSocket('udp4');
socket.on('message', (message, rinfo) => {
    if (typeof message !== 'string') return;
    heard.push(message);
    if (message === 'relayed') socket.send(heard, rinfo.port, rinfo.address);
});
socket.bind(5000);

export {};
