// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The network layer with modems (a wireless one on top, a wired one on the left; FakeModem): modem calls from async code,
// sending to hostnames, distances, foreign modems, closed and full channels. Run by StdioLibraryTest.

import * as prelude from './prelude';
import asyncMod from 'async';
import * as dgram from 'dgram';
import * as dns from 'dns';
import fs from 'fs';
import peripheral from 'peripheral';
import system from 'system';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

const CHANNEL = 65533;
const top = peripheral.getDeviceOn('top')!;
const left = peripheral.getDeviceOn('left')!;
const id = system.getComputerID();

function wait<T>(promise: Promise<T>): T { return asyncMod.unwrap(promise) as T; }
const pause = (ms: number) => wait(new Promise((resolve) => setTimeout(resolve, ms)));
const sent = (modem: string) => peripheral.call(modem, 'sent') as any[];
const isOpen = (modem: string) => peripheral.call(modem, 'isOpen', CHANNEL) as boolean;

// bind from inside async code (a Promise executor): the channel is opened all the same, without an error
let socket: dgram.Socket;
let failures: Error[] = [];
wait(new Promise<void>((resolve) => {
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
eq(wait(new Promise((resolve) => socket!.send('by name', 5000, 'seven', resolve))), null);
for (let modem of [top, left]) {
    let packet = sent(modem)[sent(modem).length - 1];
    eq(packet.dst, 7);
    eq(packet.data, 'by name');
}
// the callback of dns.lookup may use blocking calls
eq(wait(new Promise((resolve) => dns.lookup('seven', () => resolve(isOpen(top))))), true);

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
pause(300);
eq(JSON.stringify(heard), '[["wireless",12],["wired",null]]');

// a program that closes every channel does not make the listeners deaf for good
peripheral.call(top, 'closeAll');
eq(isOpen(top), false);
pause(5600);
eq(isOpen(top), true, 'opened again');
socket!.close();

// no free channel: reported, not swallowed
for (let modem of [top, left]) {
    peripheral.call(modem, 'closeAll');
    peripheral.call(modem, 'setFull', true);
}
let full = dgram.createSocket('udp4');
let error = wait(new Promise<any>((resolve) => {
    full.on('error', resolve);
    full.bind(5001, () => resolve(null));
}));
eq(error?.code, 'ENOBUFS');
let unbound = dgram.createSocket('udp4');
let sendError = wait(new Promise<any>((resolve) => unbound.send('x', 5001, '7', resolve)));
eq(sendError?.code, 'ENOBUFS');
unbound.close();
