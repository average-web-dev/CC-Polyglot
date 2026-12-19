// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The network layer with modems (a wireless one on top, a wired one on the left; FakeModem): modem calls from async code,
// sending to hostnames, distances, foreign modems, closed and full channels; rednet and gps in CC: Tweaked's wire
// format. Run by StdioLibraryTest.

import * as prelude from './prelude';
import * as dgram from 'dgram';
import * as dns from 'dns';
import fs from 'fs';
import peripheral from 'peripheral';
import system from 'system';
import * as rednet from 'rednet/promises';
import * as rednetSync from 'rednet';
import { CHANNEL_GPS } from 'gps';

const eq = prelude.eq;

const CHANNEL = 65533;
const top = peripheral.getDeviceOn('top')!;
const left = peripheral.getDeviceOn('left')!;
const id = system.getComputerID();

const pause = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));
const sent = (modem: string) => peripheral.call(modem, 'sent') as any[];
const isOpen = (modem: string) => peripheral.call(modem, 'isOpen', CHANNEL) as boolean;

// bind from inside async code (a Promise executor): the channel is opened all the same, without an error
let socket: dgram.Socket;
let failures: Error[] = [];
(await new Promise<void>((resolve) => {
    socket = dgram.createSocket('udp4');
    socket.on('error', (error: Error) => failures.push(error));
    socket.bind(5000, resolve);
}));
eq(failures.length, 0, String(failures[0]));
eq(isOpen(top), true);
eq(isOpen(left), true);

// sending to a hostname (resolved in a promise) and from async code really transmits
fs.mkdirSync('/etc', { recursive: true });
fs.writeFileSync('/etc/hosts', '7 seven\n');
eq((await new Promise((resolve) => socket!.send('by name', 5000, 'seven', resolve))), null);
for (let modem of [top, left]) {
    let packet = sent(modem)[sent(modem).length - 1];
    eq(packet.dst, 7);
    eq(packet.data, 'by name');
}
// the callback of dns.lookup may use blocking calls
eq((await new Promise((resolve) => dns.lookup('seven', () => resolve(isOpen(top))))), true);

// what arrives: a wireless modem reports the distance, a wired one's is none; a modem that is not ours is ignored;
// a copy over the second modem is dropped
let heard: unknown[] = [];
socket!.on('message', (message, rinfo) => heard.push([message, rinfo.distance]));
function deliver(via: string, name: string, packetId: number, data: string): void {
    let packet = { dgram: 1, src: 7, dst: id, sport: 1, dport: 5000, id: packetId, ttl: 0, data };
    peripheral.call(via, 'deliver', name, CHANNEL, packet, 12);
}
deliver(top, top, 1, 'wireless');
deliver(left, left, 2, 'wired');
deliver(top, 'modem_99', 3, 'foreign');
deliver(left, left, 1, 'a copy of the first');
await pause(300);
eq(JSON.stringify(heard), '[["wireless",12],["wired",null]]');

// a program that closes every channel does not make the listeners deaf for good
peripheral.call(top, 'closeAll');
eq(isOpen(top), false);
await pause(5600);
eq(isOpen(top), true, 'opened again');
socket!.close();

// no free channel: reported, not swallowed
for (let modem of [top, left]) {
    peripheral.call(modem, 'closeAll');
    peripheral.call(modem, 'setFull', true);
}
let full = dgram.createSocket('udp4');
let error = (await new Promise<any>((resolve) => {
    full.on('error', resolve);
    full.bind(5001, () => resolve(null));
}));
eq(error?.code, 'ENOBUFS');
let unbound = dgram.createSocket('udp4');
let sendError = (await new Promise<any>((resolve) => unbound.send('x', 5001, '7', resolve)));
eq(sendError?.code, 'ENOBUFS');
unbound.close();

// ── rednet in CC's wire format ──
const REPEAT = 65533, BROADCAST = 65535;
const tx = (modem: string) => peripheral.call(modem, 'transmissions') as [number, number, any][];
for (let modem of [top, left]) {
    peripheral.call(modem, 'setFull', false);
    peripheral.call(modem, 'clearSent');
}
const { relay } = require('/rom/lib/internal/rednet') as any;
const { serve, locate } = require('/rom/lib/internal/gps') as any;

// a message goes out on the recipient's channel (its id modulo 65500) and again for repeaters, on every modem
eq(await rednet.send(65507, { n: 1 }, 'p'), true);
for (let modem of [top, left]) {
    let out = tx(modem);
    eq(JSON.stringify(out.map(([channel, reply]) => [channel, reply])), JSON.stringify([[7, id % 65500], [REPEAT, id % 65500]]));
    let wire = out[0][2];
    eq(wire.nRecipient, 65507);
    eq(wire.nSender, id);
    eq(wire.sProtocol, 'p');
    eq(wire.message.n, 1);
    assert(Number.isInteger(wire.nMessageID) && wire.nMessageID >= 1, 'a CC message id');
}
eq(isOpen(top), true, 'listening on the repeat channel');
peripheral.call(top, 'clearSent');
eq(await rednet.broadcast('all'), true);
eq(JSON.stringify(tx(top).map(([channel]) => channel)), JSON.stringify([BROADCAST, REPEAT]));
eq(tx(top)[0][2].nRecipient, BROADCAST);

// what arrives: CC's copy on the repeat channel; the distance of a wireless modem only; once per message id; not on
// other channels, foreign modems or for another computer
function cc(via: string, name: string, channel: number, messageId: number, recipient: number, message: unknown, protocol?: string): void {
    let wire: any = { nMessageID: messageId, nRecipient: recipient, nSender: 9, message };
    if (protocol !== undefined) wire.sProtocol = protocol;
    peripheral.call(via, 'deliverReply', name, channel, 9, wire, 12);
}
cc(top, top, REPEAT, 501, id, new Map<unknown, unknown>([[1, 'a'], [2, 'b'], ['n', 2]]), 'cc');
cc(left, left, REPEAT, 501, id, 'a copy');
cc(left, left, REPEAT, 502, BROADCAST, 'wired broadcast');
cc(top, top, 9, 503, id, 'not the repeat channel');
cc(top, 'modem_99', REPEAT, 504, id, 'foreign');
cc(top, top, REPEAT, 505, id + 1, 'for another computer');
await pause(300);
let first = (await rednet.receive({ timeout: 0.1 }))!;
eq(first.sender, 9);
eq(first.protocol, 'cc');
eq(first.distance, 12);
eq((first.message as Map<unknown, unknown>).get(2), 'b', 'a keyed table is a Map');
let second = (await rednet.receive({ timeout: 0.1 }))!;
eq(second.message, 'wired broadcast');
eq(second.distance, null);
eq(await rednet.receive({ timeout: 0.1 }), null);

// lookups: a CC request is answered with a message to the asker; a CC response finds the host
rednetSync.host('chat', 'lobby');
peripheral.call(top, 'clearSent');
cc(top, top, REPEAT, 506, BROADCAST, { sType: 'lookup', sProtocol: 'chat' }, 'dns');
await pause(300);
let answer = tx(top);
eq(JSON.stringify(answer.map(([channel, reply]) => [channel, reply])), JSON.stringify([[9, id % 65500], [REPEAT, id % 65500]]));
eq(answer[0][2].nRecipient, 9);
eq(answer[0][2].sProtocol, 'dns');
eq(JSON.stringify(answer[0][2].message), JSON.stringify({ sType: 'lookup response', sProtocol: 'chat', sHostname: 'lobby' }));
let found = rednet.lookup('remote', 'there', { timeout: 2 });
await pause(100);
let request = tx(top).find(([channel]) => channel === BROADCAST)![2];
eq(JSON.stringify(request.message), JSON.stringify({ sType: 'lookup', sProtocol: 'remote', sHostname: 'there' }));
cc(top, top, REPEAT, 507, id, { sType: 'lookup response', sProtocol: 'remote', sHostname: 'there' }, 'dns');
eq(await found, 9);
rednetSync.unhost('chat');

// a repeater passes a message on once, on the repeat channel and the recipient's, keeping the reply channel
let stopRelay = relay();
peripheral.call(top, 'clearSent');
peripheral.call(left, 'clearSent');
cc(top, top, REPEAT, 601, 65508, 'pass me');
cc(left, left, REPEAT, 601, 65508, 'pass me');
cc(top, top, REPEAT, 602, BROADCAST, 'and me');
await pause(300);
eq(JSON.stringify(tx(left).map(([channel, reply]) => [channel, reply])), JSON.stringify([[REPEAT, 9], [8, 9], [REPEAT, 9], [BROADCAST, 9]]));
stopRelay();

// ── gps in CC's wire format ──
eq(CHANNEL_GPS, 65534);
let stopServing = serve([1, 2, 3]);
eq(peripheral.call(top, 'isOpen', CHANNEL_GPS), true);
peripheral.call(top, 'clearSent');
peripheral.call(left, 'clearSent');
peripheral.call(top, 'deliverReply', top, CHANNEL_GPS, 4321, 'PING', 12);
peripheral.call(left, 'deliverReply', left, CHANNEL_GPS, 4321, 'PING', 12);
peripheral.call(top, 'deliverReply', top, CHANNEL_GPS, 4321, 'PONG', 12);
await pause(300);
eq(JSON.stringify(tx(top)), JSON.stringify([[4321, CHANNEL_GPS, [1, 2, 3]]]), 'answered on the reply channel');
eq(tx(left).length, 0, 'a wired modem measures no distance: no answer');
stopServing();

// locate: PING on the GPS channel, answers with their distances; the channel is closed again afterwards
for (let modem of [top, left]) peripheral.call(modem, 'close', CHANNEL_GPS);
peripheral.call(top, 'clearSent');
let located = locate(2);
eq(JSON.stringify(tx(top)), JSON.stringify([[CHANNEL_GPS, CHANNEL_GPS, 'PING']]));
eq(peripheral.call(top, 'isOpen', CHANNEL_GPS), true);
let target = [5, 6, 7];
for (let host of [[15, 6, 7], [5, 16, 7], [5, 6, 17], [15, 16, 17]]) {
    let d = Math.hypot(host[0] - target[0], host[1] - target[1], host[2] - target[2]);
    peripheral.call(top, 'deliverReply', top, CHANNEL_GPS, CHANNEL_GPS, host, d);
}
peripheral.call(top, 'deliverReply', top, CHANNEL_GPS, 77, [0, 0, 0], 1);
let result = await located;
eq(result.hosts, 4);
eq(JSON.stringify([result.point.x, result.point.y, result.point.z].map((n: number) => Math.round(n * 100) / 100)), JSON.stringify(target));
eq(peripheral.call(top, 'isOpen', CHANNEL_GPS), false, 'closed again');
