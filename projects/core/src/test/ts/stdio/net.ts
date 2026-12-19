// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The networking libraries on one computer without modems: hostname and dns lookups (static), dgram sockets over the
// loopback, rednet, and the GPS arithmetic. Several computers (modems, repeaters, GPS) are the gametests. Run by
// StdioLibraryTest.

import * as prelude from './prelude';
import * as dgram from 'dgram';
import * as dns from 'dns';
import * as dnsPromises from 'dns/promises';
import fs from 'fs';
import os from 'os';
import system from 'system';
import { spawn, spawnSync } from 'child_process';
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';

const eq = prelude.eq, throws = prelude.throws;

// ROM internals are required, not imported (an import would pull the ROM source into this program).
const { hostname, setHostname } = require('/rom/lib/internal/hostname') as any;
const { solve, trilaterate } = require('/rom/lib/internal/gps') as any;
const { LOOPBACK } = require('/rom/lib/internal/rednet') as any;

async function rejection(promise: Promise<unknown>): Promise<any> {
    try {
        await promise;
    } catch (e) {
        return e;
    }
    assert(false, 'expected a rejection');
}

const id = system.getComputerID();

// ── hostname ──
eq(hostname(), `computer-${id}`);
system.setComputerLabel('My Lab');
eq(hostname(), 'My-Lab', 'the label, blanks become -');
setHostname('door');
eq(hostname(), 'door');
eq(os.hostname(), 'door', 'os.hostname reads /etc/hostname');
eq(fs.readFileSync('/etc/hostname', 'utf8'), 'door\n');
throws(() => setHostname('not valid'), undefined, 'L50');
for (let reserved of ['42', 'localhost', 'Localhost', 'broadcast']) {
    throws(() => setHostname(reserved), undefined, reserved + ' is no hostname');
}
setHostname('door');
fs.writeFileSync('/etc/hostname', '# comment\n\n  Gate  \n');
eq(hostname(), 'Gate', 'first line that is no comment');

// ── dns ──
fs.writeFileSync('/etc/hosts', `# static\n7 mill lumber  # alias\nxx broken\n9 Mill\n`);
eq(((await dnsPromises.lookup('12')) as any).address, '12', 'ids resolve to themselves');
eq(((await dnsPromises.lookup('localhost')) as any).address, String(id));
eq(((await dnsPromises.lookup('gate')) as any).address, String(id), 'own hostname, any case');
eq(((await dnsPromises.lookup('MILL')) as any).address, '7', 'hosts file, first entry wins');
eq(((await dnsPromises.lookup('lumber')) as any).family, 0);
eq(JSON.stringify((await dnsPromises.lookup('mill', { all: true }))), '[{"address":"7","family":0}]');
let notFound = (await rejection(dnsPromises.lookup('nowhere', { timeout: 0.1 })));
eq(notFound.code, 'ENOTFOUND');
eq(notFound.message, 'getaddrinfo ENOTFOUND nowhere');
let viaCallback = (await new Promise<[Error | null, any, any]>((resolve) => {
    dns.lookup('mill', (error, address, family) => resolve([error, address, family]));
}));
eq(viaCallback[1], '7');
eq(viaCallback[2], 0);
throws(() => (dns.lookup as any)('mill'), 'ERR_INVALID_ARG_TYPE', 'L70');

// ── dgram on the loopback ──
function onceMessage(socket: any): Promise<[any, any]> {
    return new Promise((resolve) => socket.once('message', (msg: any, rinfo: any) => resolve([msg, rinfo])));
}

let receiver = dgram.createSocket('udp4');
let listening = new Promise<void>((resolve) => receiver.bind(5000, resolve));
await listening;
eq(receiver.address().port, 5000);
eq(receiver.address().address, String(id));

let sender = dgram.createSocket('udp4');
let incoming = onceMessage(receiver);
sender.send('hello', 5000, String(id));
let [text, from] = (await incoming);
eq(text, 'hello');
eq(from.address, String(id));
eq(from.family, 'computer');
eq(from.size, 5);
eq(from.distance, null);
eq(from.broadcast, false);
assert(from.port >= 49152, 'an unbound sender binds an ephemeral port');

// structured values arrive as they were sent; a name works as the address
incoming = onceMessage(receiver);
let data = new Uint8Array([1, 2, 3]);
sender.send({ list: [1, 'two', { three: 3 }], data }, 5000, 'gate');
let [object] = (await incoming);
eq(JSON.stringify(object.list), '[1,"two",{"three":3}]');
eq(object.data.length, 3);

// what cannot be cloned is not sent, on any path (another program would get a structured clone)
let cloneError = (await new Promise<any>((resolve) => {
    sender.send({ f() {} }, 5000, String(id), (error) => resolve(error));
}));
eq(cloneError?.name, 'DataCloneError');

// a reply goes to the sender's port; the socket does not hear itself
incoming = onceMessage(sender);
receiver.send('pong', from.port, from.address);
eq((await incoming)[0], 'pong');

// send with a callback and (msg, offset, length, port, address)
incoming = onceMessage(receiver);
let sentBytes = (await new Promise<number>((resolve) => {
    sender.send('0123456789', 2, 3, 5000, String(id), (error, bytes) => resolve(error === null ? bytes! : -1));
}));
eq(sentBytes, 3);
eq((await incoming)[0], '234');

// broadcast needs setBroadcast; the sender is excluded, other sockets of the computer hear it
let denied = (await new Promise<any>((resolve) => sender.send('x', 5000, dgram.BROADCAST, (error) => resolve(error))));
eq(denied.code, 'EACCES');
sender.setBroadcast(true);
incoming = onceMessage(receiver);
let echoed = false;
sender.once('message', () => { echoed = true; });
let noModem = new Promise<any>((resolve) => sender.send('all', 5000, dgram.BROADCAST, (error) => resolve(error)));
eq((await noModem).code, 'ENETUNREACH', 'a broadcast needs a modem too');
eq((await incoming)[0], 'all', 'but this computer\'s sockets get it');
await new Promise((resolve) => setTimeout(resolve, 100));
eq(echoed, false, 'a socket does not receive its own broadcast');

// errors
let busy = dgram.createSocket('udp4');
let busyError = (await new Promise<any>((resolve) => { busy.on('error', resolve); busy.bind(5000); }));
eq(busyError.code, 'EADDRINUSE');
busy.close();
throws(() => sender.send('x', 0, '1'), 'ERR_SOCKET_BAD_PORT', 'L132');
throws(() => sender.send('x', 70000, '1'), 'ERR_SOCKET_BAD_PORT', 'L133');
throws(() => dgram.createSocket('udp4').address(), 'ERR_SOCKET_DGRAM_NOT_RUNNING', 'L134');
let unreachable = (await new Promise<any>((resolve) => sender.send('x', 5000, '99', (error) => resolve(error))));
eq(unreachable.code, 'ENETUNREACH', 'no modem');
let unknownName = (await new Promise<any>((resolve) => {
    sender.send('x', 5000, 'nowhere-at-all', (error) => resolve(error));
}));
eq(unknownName.code, 'ENOTFOUND');

// reuseAddr: both sockets get the datagram
let shared1 = dgram.createSocket({ type: 'udp4', reuseAddr: true });
let shared2 = dgram.createSocket({ type: 'udp4', reuseAddr: true });
shared1.bind(5001);
shared2.bind(5001);
let heard1 = onceMessage(shared1), heard2 = onceMessage(shared2);
sender.send('both', 5001, String(id));
eq((await heard1)[0], 'both');
eq((await heard2)[0], 'both');

// close frees the port and emits 'close'
let closed = new Promise<void>((resolve) => receiver.close(resolve));
await closed;
throws(() => receiver.address(), 'ERR_SOCKET_DGRAM_NOT_RUNNING', 'L155');
throws(() => receiver.send('x', 5000, '1'), 'ERR_SOCKET_DGRAM_NOT_RUNNING', 'L156');
let again = dgram.createSocket('udp4');
await new Promise<void>((resolve) => again.bind(5000, resolve));
again.close();
for (let socket of [sender, shared1, shared2]) socket.close();
eq(sender.setTTL(0), 0);

// ── rednet over the loopback: messages of "other programs" are emitted as they would arrive (CC's wire) ──
let nextMessageId = 1000;
function arrive(sender: number, message: unknown, protocol?: string, messageId = nextMessageId++): void {
    let wire: any = { nMessageID: messageId, nRecipient: id, nSender: sender, message };
    if (protocol !== undefined) wire.sProtocol = protocol;
    system.emit(LOOPBACK, wire);
}
const settle = () => new Promise((resolve) => setTimeout(resolve, 100));

// receive: nothing yet → null after the timeout
eq(await rednetPromises.receive({ timeout: 0.1 }), null);
// a message that arrives before receive is called is queued (the state exists since the call above)
arrive(5, 'first', 'a');
arrive(5, new Map<unknown, unknown>([[1, 'one'], ['n', 2]]), 'b');
await settle();
let b = (await rednetPromises.receive({ protocol: 'b', timeout: 1 }))!;
eq(b.sender, 5);
eq(b.protocol, 'b');
eq(b.distance, null);
eq((b.message as Map<unknown, unknown>).get(1), 'one', 'number keys stay numbers');
let a = (await rednetPromises.receive({ timeout: 1 }))!;
eq(a.message, 'first');
eq(await rednetPromises.receive({ timeout: 0.05 }), null, 'the queue is empty');

// a message counts once (its id), however many copies arrive
arrive(5, 'once', undefined, 77);
arrive(5, 'once', undefined, 77);
await settle();
eq((await rednetPromises.receive({ timeout: 0.1 }))!.message, 'once');
eq(await rednetPromises.receive({ timeout: 0.05 }), null, 'the copy was dropped');
// not for this computer, or not a rednet message: ignored
system.emit(LOOPBACK, { nMessageID: 78, nRecipient: id + 1, nSender: 5, message: 'other' });
system.emit(LOOPBACK, { nMessageID: 79, nRecipient: id, message: 'no sender' });
await settle();
eq(await rednetPromises.receive({ timeout: 0.05 }), null);

// on('message') gets what nobody waits for
let heard: any[] = [];
let listener = (message: any) => heard.push(message);
rednet.on('message', listener);
arrive(5, 'x');
await settle();
eq(heard.length, 1);
eq(heard[0].message, 'x');
eq(heard[0].protocol, undefined);
rednet.off('message', listener);
throws(() => (rednet as any).on('other', listener), 'ERR_INVALID_ARG_VALUE', 'L192');

// a blocked receive is served as the message arrives
let pending = rednetPromises.receive({ from: 6, timeout: 2 });
arrive(5, 'not from 6');
arrive(6, 'later');
eq((await pending)!.message, 'later');
eq((await rednetPromises.receive({ timeout: 0.1 }))!.message, 'not from 6');

// a message to this computer comes back, from this computer
eq(await rednetPromises.send(id, { to: 'me' }, 'self'), true);
let self = (await rednetPromises.receive({ protocol: 'self', timeout: 1 }))!;
eq(self.sender, id);
eq((self.message as any).to, 'me');

// host / lookup (CC's: protocol "dns", sType "lookup" / "lookup response")
rednet.host('chat', 'lobby');
eq(await rednetPromises.lookup('chat', 'lobby', { timeout: 0.1 }), id, 'this computer hosts it');
eq(await rednetPromises.lookup('chat', 'nobody', { timeout: 0.1 }), undefined);
eq(JSON.stringify(await rednetPromises.lookup('chat', undefined, { timeout: 0.1 })), JSON.stringify([id]));
// a request (of this computer, so the response comes back here): both are messages of protocol "dns", as in CC
while (await rednetPromises.receive({ protocol: 'dns', timeout: 0.05 }) !== null) { /* the lookups' requests */ }
arrive(id, { sType: 'lookup', sProtocol: 'chat', sHostname: 'lobby' }, 'dns');
let request = (await rednetPromises.receive({ protocol: 'dns', timeout: 1 }))!;
eq((request.message as any).sType, 'lookup');
let response = (await rednetPromises.receive({ protocol: 'dns', timeout: 1 }))!;
eq(JSON.stringify(response.message), JSON.stringify({ sType: 'lookup response', sProtocol: 'chat', sHostname: 'lobby' }));
rednet.unhost('chat');
eq(await rednetPromises.lookup('chat', 'lobby', { timeout: 0.1 }), undefined);

// send to a computer without a modem fails; names that do not exist too
eq(await rednetPromises.send(99, 'x'), false);
eq(await rednetPromises.send('nowhere-at-all', 'x'), false);
eq((await rednetPromises.broadcast('x')), false, 'no modem, nothing went out');
throws(() => rednetPromises.send(1.5, 'x'), 'ERR_OUT_OF_RANGE', 'a fraction is no computer id');
eq(rednet.CHANNEL_BROADCAST, 65535);
eq(rednet.CHANNEL_REPEAT, 65533);
eq(rednet.MAX_ID_CHANNELS, 65500);

// lookups with several hosts: faked responses of computers 7 and 9
function fakeHost(src: number, name: string): void {
    arrive(src, { sType: 'lookup response', sProtocol: 'chat', sHostname: name }, 'dns');
}
let everyone = rednetPromises.lookup('chat', undefined, { timeout: 0.3 });
fakeHost(9, 'b');
fakeHost(7, 'a');
fakeHost(7, 'a again');
eq(JSON.stringify((await everyone)), '[7,9]', 'without a name: all hosts, once each, by id');
let began = system.clock();
let first = rednetPromises.lookup('chat', 'a', { timeout: 5 });
fakeHost(8, 'zzz');
fakeHost(7, 'a');
eq((await first), 7, 'with a name: the host of that name');
assert(system.clock() - began < 2, 'with a name, the first answer ends the wait');

// ── GPS arithmetic ──
type Fix = { p: [number, number, number]; d: number };
function fixAt(target: [number, number, number], p: [number, number, number]): Fix {
    return { p, d: Math.sqrt((p[0] - target[0]) ** 2 + (p[1] - target[1]) ** 2 + (p[2] - target[2]) ** 2) };
}
let me: [number, number, number] = [10, 70, -20];
let hosts: [number, number, number][] = [[0, 64, 0], [30, 64, 0], [0, 64, 30], [15, 90, 15]];
let fixes = hosts.map((p) => fixAt(me, p));
eq(JSON.stringify(trilaterate(fixes[0], fixes[1], fixes[2]).length), '2', 'three hosts in a plane: two mirrored answers');
eq(JSON.stringify(solve(fixes)), JSON.stringify([me]), 'a fourth host decides');
eq(solve(fixes.slice(0, 3))!.length, 2);
eq(solve(fixes.slice(0, 2)), undefined);
// collinear hosts give nothing
eq(trilaterate(fixAt(me, [0, 0, 0]), fixAt(me, [1, 0, 0]), fixAt(me, [2, 0, 0])).length, 0);
// the client in the plane of the hosts has one answer
let inPlane: [number, number, number] = [5, 64, 5];
eq(JSON.stringify(solve(hosts.slice(0, 3).map((p) => fixAt(inPlane, p)))), JSON.stringify([inPlane]));
// hosts that announce their modem blocks' positions while the distances are measured from their computers
let announced: [number, number, number][] = [[0, -60, 10], [0, -50, 0], [10, -60, 0]];
let computers: [number, number, number][] = [[0, -60, 9], [0, -51, 0], [9, -60, 0]];
let turtle: [number, number, number] = [5, -61, 5];
let wrong = computers.map((p, i) => ({ p: announced[i], d: fixAt(turtle, p).d }));
eq(solve(wrong), 'inconsistent', 'no point at those distances: not a wrong position in the plane');
eq(JSON.stringify(solve(computers.map((p) => fixAt(turtle, p)))), JSON.stringify([turtle]), 'the computers\' positions');
eq(solve([...fixes.slice(0, 3), { p: hosts[3], d: fixes[3].d + 3 }]), 'inconsistent', 'a fourth host that does not fit');

// ── GPS properties: random block positions and hosts (seeded, so a failure repeats) ──
type P = [number, number, number];
function random(seed: number): () => number {
    // mulberry32: a small PRNG with a fixed sequence per seed
    return () => {
        seed = (seed + 0x6D2B79F5) | 0;
        let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
        t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
        return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
}
const SEED = 87;
const CASES = 300;
const RANGE = 200;
const next = random(SEED);
const block = (): number => Math.floor(next() * 2 * RANGE) - RANGE;
const point = (): P => [block(), block(), block()];
const minus = (a: P, b: P): P => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const norm = (a: P): number => Math.hypot(a[0], a[1], a[2]);
const crossOf = (a: P, b: P): P => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
// Well-conditioned hosts only: the first three clearly not on a line, the fourth clearly off their plane.
const MIN_SINE = 0.3;
const MIN_PLANE_DISTANCE = 4;
let checked = 0;
while (checked < CASES) {
    let target = point();
    let [a, b, c, d] = [point(), point(), point(), point()];
    let normal = crossOf(minus(b, a), minus(c, a));
    if (norm(normal) < MIN_SINE * norm(minus(b, a)) * norm(minus(c, a))) continue;
    let planeDistance = Math.abs(normal[0] * (d[0] - a[0]) + normal[1] * (d[1] - a[1]) + normal[2] * (d[2] - a[2])) / norm(normal);
    if (planeDistance < MIN_PLANE_DISTANCE) continue;
    checked++;
    let caseName = `seed ${SEED}, case ${checked}: target ${target}, hosts ${[a, b, c, d].map((p) => `[${p}]`).join(' ')}`;
    let three = solve([a, b, c].map((p) => fixAt(target, p))) as P[];
    assert(Array.isArray(three) && three.some((p) => p.join() === target.join()), 'three hosts: the target is a candidate, ' + caseName);
    eq(JSON.stringify(solve([a, b, c, d].map((p) => fixAt(target, p)))), JSON.stringify([target]), 'four hosts: ' + caseName);
}

// ── chat rules (CC: Tweaked's chat messages) ──
const { Room } = require('/rom/lib/internal/chat') as any;
let room = new Room('lobby');
// computer:user:type[ text]
const lines = (out: any[]) => out.map((o) => `${o.to}:${o.message.nUserID}:${o.message.sType}${o.message.sText !== undefined ? ' ' + o.message.sText : ''}`).join('|');
const login = (computer: number, user: number, nick: string, now: number) => room.handle(computer, { sType: 'login', nUserID: user, sUsername: nick }, now);
const chat = (computer: number, user: number, text: string, now: number) => room.handle(computer, { sType: 'chat', nUserID: user, sText: text }, now);
eq(lines(login(1, 11, 'ann', 0)), '1:11:text * ann has joined the chat|1:11:text * Connected Users: ann|1:11:ping to client');
// a message from Lua arrives as a Map
eq(lines(room.handle(2, new Map<string, unknown>([['sType', 'login'], ['nUserID', 22], ['sUsername', 'bob']]), 1)),
    '1:11:text * bob has joined the chat|2:22:text * bob has joined the chat|2:22:text * Connected Users: ann bob|2:22:ping to client');
eq(lines(login(3, 33, 'ANN', 1)), '3:33:text * The nick ANN is taken|3:33:kick');
eq(lines(login(3, 22, 'carl', 1)), '3:22:text * That user id is in use, join again|3:22:kick');
eq(lines(chat(3, 33, 'hi', 1)), '', 'not logged in');
eq(lines(chat(3, 22, 'hi', 1)), '', 'another computer cannot speak for a user');
eq(lines(chat(1, 11, 'hello', 2)), '1:11:text <ann> hello|2:22:text <ann> hello');
eq(lines(chat(2, 22, '/me waves', 2)), '1:11:text * bob waves|2:22:text * bob waves');
eq(lines(chat(2, 22, '/me', 2)), '2:22:text * Usage: /me [words]');
eq(lines(chat(2, 22, '/nick ann', 2)), '2:22:text * The nick ann is taken');
eq(lines(chat(2, 22, '/nick rob', 2)), '1:11:text * bob is now known as rob|2:22:text * bob is now known as rob');
eq(lines(chat(1, 11, '/users', 3)), '1:11:text * Connected Users:|1:11:text * ann rob');
eq(lines(chat(1, 11, '/help', 3)), '1:11:text * Available commands:|1:11:text * /me /nick /users /help /logout');
eq(lines(chat(1, 11, '/bogus', 3)), '1:11:text * Unrecognised command: /bogus');
eq(lines(room.handle(2, { sType: 'ping to server', nUserID: 22 }, 3)), '2:22:pong to client');
eq(lines(room.ping(11)), '2:22:ping to client', 'the host pings everybody but its own user');
eq(room.expire(20, 11).length, 0, 'nobody is idle yet');
eq(lines(room.expire(40, 11)), '1:11:text * rob has timed out', 'rob was silent, ann (the host) is never dropped');
login(2, 22, 'rob', 41);
eq(lines(room.close(11)), '2:22:kick', 'closing kicks everybody but the host\'s user');
eq(lines(room.handle(2, { sType: 'logout', nUserID: 22 }, 42)), '1:11:text * rob has left the chat');
eq(room.nicks().join(), 'ann');
// what a host sends is never answered, nor anything that is no chat message
for (let hostMessage of ['text', 'ping to client', 'pong to client', 'kick']) {
    eq(room.handle(1, { sType: hostMessage, nUserID: 11, sText: 'x' }, 50).length, 0, 'no answer to ' + hostMessage);
}
eq(room.handle(5, { t: 'join', nick: 'old' }, 50).length, 0);
eq(room.handle(5, 'text', 50).length, 0);

// ── programs ──
function run(name: string, ...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/os/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// A program that needs the echo service of this computer: the service runs in the test's process (the root), which
// must not block in spawnSync meanwhile.
function runAsync(name: string, ...args: string[]): Promise<{ status: number | null; out: string; err: string }> {
    return new Promise((resolve) => {
        let child = spawn('/rom/os/bin/' + name, args, { stdio: 'pipe' });
        let out = '', err = '';
        child.stdout!.on('data', (chunk: string) => { out += chunk; });
        child.stderr!.on('data', (chunk: string) => { err += chunk; });
        child.on('close', (code: number | null) => resolve({ status: code, out, err }));
    });
}

fs.writeFileSync('/etc/hostname', 'Gate\n');
eq(run('hostname').out, 'Gate\n');
eq(run('hostname', 'door').status, 0);
eq(run('hostname').out, 'door\n');
eq(run('hostname', 'not valid').status, 1);
eq(run('hostname', '42').status, 1);
eq(run('hostname', 'a', 'b').status, 2);

(require('/rom/lib/internal/netd') as { start(): void }).start();
// The echo service ignores broadcasts and senders on well-known ports (two echo services must not answer each other).
let probe = dgram.createSocket('udp4');
let probed: unknown[] = [];
probe.on('message', (msg) => probed.push(msg));
probe.setBroadcast(true);
await new Promise<void>((resolve) => probe.bind(600, resolve));
probe.send('from a low port', 7, String(id));
probe.send('broadcast', 7, dgram.BROADCAST, () => {});
let probeHigh = dgram.createSocket('udp4');
probeHigh.on('message', (msg) => probed.push(msg));
await new Promise<void>((resolve) => probeHigh.bind(40000, resolve));
probeHigh.send('ordinary', 7, String(id));
await new Promise((resolve) => setTimeout(resolve, 300));
eq(JSON.stringify(probed), '["ordinary"]', 'only the ordinary echo request is answered');
probe.close();
probeHigh.close();
let ping = await runAsync('ping', '-c', '2', 'localhost');
eq(ping.status, 0, ping.err + ping.out);
eq(ping.out.indexOf(`reply from ${id}: seq=2`) > 0, true, ping.out);
eq(ping.out.indexOf('2 sent, 2 received, 0% loss') > 0, true, ping.out);
let lost = run('ping', '-c', '1', '-W', '0.2', '12');
eq(lost.status, 1, 'no modem, no reply');
eq(lost.out.indexOf('no reply from 12') > 0, true, lost.out);
eq(run('ping', 'nowhere-at-all').err, 'ping: nowhere-at-all: Name or computer not known\n');
eq(run('ping').status, 2);
eq(run('ping', '-c', '0', 'x').status, 2);

let noGps = run('gps', 'locate', '-t', '0.2');
eq(noGps.status, 1);
eq(noGps.err, 'gps: no answer (the hosts must be in range of the modem)\n');
eq(run('gps').status, 2);
eq(run('gps', 'host', '1', '2').status, 2);
eq(run('gps', 'nope').status, 2);

eq(run('chat').status, 2);
eq(run('chat', 'join', 'lobby').status, 2);
eq(run('chat', 'host', 'lobby', 'bad nick!').status, 2);
eq(run('chat', 'host', 'lobby', 'ann').err, 'chat: needs a terminal\n');
