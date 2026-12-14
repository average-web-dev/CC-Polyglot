// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 13 ("jsbox"), the JS end of net_test.lua_wire.lua: dgram, a hostname, rednet and a GPS answer between a JS
// and a Lua computer, in both directions, on a wired network of their own (the other network tests' wireless modems
// would hear the GPS hosts). This side asks the Lua computer and answers its questions.
import * as dgram from 'dgram';
import * as dns from 'dns/promises';
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';
import fs from 'fs';

fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/hostname', 'jsbox\n');
(require('/rom/lib/internal/netd') as { start(): void }).start();
// Answers the Lua computer's raw GPS question.
(require('/rom/lib/internal/gps') as { serve(position: [number, number, number]): () => void }).serve([2004, 2005, 2006]);

interface Heard { message: any; rinfo: dgram.RemoteInfo }

/** Send `message` every half second until a datagram that `accept` takes arrives (at most 40 times). */
function ask(socket: dgram.Socket, message: unknown, port: number, address: string, accept: (m: any) => boolean): Promise<Heard> {
    return new Promise<Heard>((resolve, reject) => {
        let tries = 0;
        let onMessage = (m: any, rinfo: dgram.RemoteInfo) => {
            if (!accept(m)) return;
            clearInterval(timer);
            socket.off('message', onMessage);
            resolve({ message: m, rinfo });
        };
        socket.on('message', onMessage);
        let timer = setInterval(() => {
            if (++tries > 40) {
                clearInterval(timer);
                reject(new Error('no answer to ' + JSON.stringify(message)));
            } else {
                socket.send(message, port, address);
            }
        }, 500);
        socket.send(message, port, address);
    });
}

let socket = dgram.createSocket('udp4');
socket.setBroadcast(true);
// The Lua computer's datagrams: answered with what arrived, so it can check how its values came over.
// rednet: this computer hosts a name and answers protocol 'q' with n + 1.
rednet.host('chat', 'jslobby');
rednet.on('message', (m) => {
    if (m.protocol === 'q') void rednetPromises.send(m.sender, { n: (m.message as { n: number }).n + 1 }, 'q');
});

// The Lua computer says "ready" (until answered) once its netd, hosts and sockets run: a cold Lua and JS start take
// real time, while the timers count game ticks, which run faster here.
let luaReady = new Promise<void>((resolve) => {
    socket.on('message', (message, rinfo) => {
        if (message?.kind === 'ready') {
            socket.send({ kind: 'go' }, rinfo.port, rinfo.address);
            resolve();
        }
    });
});
socket.on('message', (message, rinfo) => {
    if (message?.kind === 'ping') socket.send({ kind: 'pong', got: message, isArray: Array.isArray(message.list) }, rinfo.port, rinfo.address);
});
await new Promise<void>((resolve) => socket.bind(6100, resolve));
await luaReady;

// dgram to the Lua computer by its hostname (asked on the network: the Lua computer's netd answers).
// Datagrams can still be lost: ask again until it answers.
async function retry<T>(attempt: () => Promise<T | undefined>): Promise<T | undefined> {
    for (let i = 0; i < 20; i++) {
        let result = await attempt().catch(() => undefined);
        if (result !== undefined) return result;
    }
    return undefined;
}

let found = await retry(() => dns.lookup('luabox', { timeout: 2 }) as Promise<{ address: string }>);
test.eq('14', found?.address);
let hello = await ask(socket, { kind: 'hello', list: [1, 2], nested: { flag: true, text: 'x' } }, 6100, 'luabox', (m) => m?.kind === 'hello back');
test.eq('14', hello.rinfo.address);
test.eq(6100, hello.rinfo.port);
test.eq(null, hello.rinfo.distance, 'a wired network has no distance');
test.eq(JSON.stringify([1, 2]), JSON.stringify(hello.message.got.list), 'the array as Lua saw it, sent back');
test.eq(true, Array.isArray(hello.message.got.list), 'a Lua list arrives as an array');
test.eq(true, hello.message.got.nested.flag);
test.eq('x', hello.message.got.nested.text);
test.eq(true, hello.message.luaSawList, 'the array was a Lua list');

// rednet with the Lua computer: its hosted name, a message and its answer.
test.eq(14, await retry(() => rednetPromises.lookup('chat', 'lualobby', { timeout: 2 })));
let answer: rednet.Message | null = null;
for (let attempt = 0; attempt < 20 && answer === null; attempt++) {
    test.eq(true, await rednetPromises.send('luabox', { n: 1 }, 'p'));
    answer = await rednetPromises.receive({ protocol: 'p', timeout: 1 });
}
test.assert(answer !== null, 'no answer by rednet');
test.eq(14, answer!.sender);
test.eq(2, (answer!.message as { n: number }).n);

// The Lua computer's GPS host answers.
let gpsSocket = dgram.createSocket('udp4');
gpsSocket.setBroadcast(true);
gpsSocket.setTTL(0);
await new Promise<void>((resolve) => gpsSocket.bind(0, resolve));
let position = await ask(gpsSocket, { gps: 'locate' }, 65534, dgram.BROADCAST, (m) => m?.gps === 'position' && m.x === 1007);
test.eq('14', position.rinfo.address);
test.eq(JSON.stringify({ gps: 'position', x: 1007, y: 1008, z: 1009 }), JSON.stringify(position.message));
gpsSocket.close();

// Tell the Lua computer that this side is done, until it confirms.
await ask(socket, { kind: 'done' }, 6100, '14', (m) => m?.kind === 'bye');

export {};
