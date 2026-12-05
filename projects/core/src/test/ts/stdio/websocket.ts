// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// WebSocket, MessageEvent and CloseEvent (#67, 17.10) against the test server of the core HTTP tests (its port is in
// /server.js): `/ws` answers text with the upper-case text, binary with the same bytes, `binary` with the bytes
// 1, 2, 3 and `close` with a close frame (4001, "bye"). Run by WebGlobalsHttpTest.

import * as prelude from './prelude';
import asyncMod from 'async';
import tp from 'timers/promises';

const eq = prelude.eq, throws = prelude.throws;

function wait<T>(promise: Promise<T>): T { return asyncMod.unwrap(promise) as T; }

const { port } = require('/server.js') as { port: number };
const url = 'ws://127.0.0.1:' + port + '/ws';

/** The next event of `type`. */
function next<T extends Event = Event>(socket: WebSocket, type: string): Promise<T> {
    return new Promise<T>(function (resolve) {
        socket.addEventListener(type, function (event) { resolve(event as T); }, { once: true });
    });
}

function bytesOf(buffer: ArrayBuffer): string { return Array.from(new Uint8Array(buffer)).join(); }

// ── constructor ──
eq(typeof WebSocket, 'function');
eq(WebSocket.CONNECTING + ',' + WebSocket.OPEN + ',' + WebSocket.CLOSING + ',' + WebSocket.CLOSED, '0,1,2,3');
let bad: any = throws(function () { new WebSocket('ftp://x/'); });
eq(bad instanceof DOMException && bad.name, 'SyntaxError');
eq((throws(function () { new WebSocket('ws://x/#frag'); }) as any).name, 'SyntaxError', 'no fragments');
eq((throws(function () { new WebSocket('/relative'); }) as any).name, 'SyntaxError');
eq((throws(function () { new WebSocket('ws://x/', ['a', 'a']); }) as any).name, 'SyntaxError', 'duplicate subprotocols');
eq((throws(function () { new WebSocket('ws://x/', 'bad protocol'); }) as any).name, 'SyntaxError');
throws(function () { (WebSocket as any)(); });

let socket = new WebSocket(url);
eq(socket.url, url);
eq(socket.readyState, WebSocket.CONNECTING);
eq(socket.CONNECTING, 0);
eq(socket.binaryType, 'arraybuffer');
eq(socket.bufferedAmount, 0);
eq(socket.extensions, '');
eq(socket.protocol, '');
eq(socket.onopen, null);
eq(socket instanceof EventTarget, true);
eq((throws(function () { socket.send('too early'); }) as any).name, 'InvalidStateError', 'send while connecting');
eq((throws(function () { socket.binaryType = 'blob' as any; }) as any).name, 'NotSupportedError');
eq(new WebSocket('http://127.0.0.1:' + port + '/ws').url, url, 'http: becomes ws:');
eq(Object.prototype.toString.call(socket), '[object WebSocket]');

// ── open, text, close ──
let order: string[] = [];
socket.onopen = function (event) { order.push('onopen:' + event.type + ':' + (event.target === socket)); };
socket.addEventListener('open', function () { order.push('listener'); });
wait(next(socket, 'open'));
eq(socket.readyState, WebSocket.OPEN);
eq(order.join(), 'onopen:open:true,listener', 'the handler property keeps its place among the listeners');

socket.send('hello');
let message = wait(next<MessageEvent>(socket, 'message'));
eq(message.data, 'HELLO');
eq(message instanceof MessageEvent, true);
eq(message.origin, '');
eq(message.target, socket);

let viaProperty = new Promise<string>(function (resolve) { socket.onmessage = function (event) { resolve(event.data as string); }; });
socket.send('again');
eq(wait(viaProperty), 'AGAIN', 'onmessage');
socket.onmessage = null;
eq(socket.onmessage, null);

// binary: ArrayBuffers in, ArrayBuffers out
socket.send(new Uint8Array([9, 8, 7]));
let binary = wait(next<MessageEvent>(socket, 'message'));
eq(binary.data instanceof ArrayBuffer, true);
eq(bytesOf(binary.data), '9,8,7');
socket.send(new Uint8Array([1, 2, 3, 4, 5]).subarray(1, 4));
eq(bytesOf(wait(next<MessageEvent>(socket, 'message')).data), '2,3,4', 'a view sends only what it covers');
socket.send(new Uint16Array([0x0201]).buffer);
eq(bytesOf(wait(next<MessageEvent>(socket, 'message')).data), '1,2');
socket.send('binary');
eq(bytesOf(wait(next<MessageEvent>(socket, 'message')).data), '1,2,3', 'a binary frame from the server');
socket.send('héllo €');
eq(wait(next<MessageEvent>(socket, 'message')).data, 'HÉLLO €');

// messages in a burst arrive in order
let received: string[] = [];
let burst = new Promise<void>(function (resolve) {
    socket.addEventListener('message', function listener(event) {
        received.push((event as MessageEvent).data as string);
        if (received.length === 5) {
            socket.removeEventListener('message', listener as any);
            resolve();
        }
    });
});
for (let i = 1; i <= 5; i++) socket.send('m' + i);
wait(burst);
eq(received.join(), 'M1,M2,M3,M4,M5');

// a client close
let closing = next<CloseEvent>(socket, 'close');
socket.close(1000, 'done');
eq(socket.readyState, WebSocket.CLOSING);
let closed = wait(closing);
eq(closed instanceof CloseEvent, true);
eq(closed.code, 1000);
eq(closed.reason, 'done');
eq(closed.wasClean, true);
eq(socket.readyState, WebSocket.CLOSED);
socket.send('ignored');
socket.close();

// close() arguments
let other = new WebSocket(url);
eq((throws(function () { other.close(1001); }) as any).name, 'InvalidAccessError', 'only 1000 and 3000-4999');
eq((throws(function () { other.close(1000, 'x'.repeat(124)); }) as any).name, 'SyntaxError', 'reason: at most 123 bytes');
wait(next(other, 'open'));
let plainClose = next<CloseEvent>(other, 'close');
other.close();
let plain = wait(plainClose);
eq(plain.code, 1005, 'no status given');
eq(plain.reason, '');

// the server closes
socket = new WebSocket(url);
wait(next(socket, 'open'));
let serverClose = next<CloseEvent>(socket, 'close');
socket.send('close');
let byServer = wait(serverClose);
eq(byServer.code, 4001);
eq(byServer.reason, 'bye');
eq(byServer.wasClean, true);
eq(socket.readyState, WebSocket.CLOSED);

// ── failing connections: error, then close with 1006 ──
function failure(address: string): string {
    let failing = new WebSocket(address);
    let events: string[] = [];
    failing.onerror = function (event) { events.push('error:' + event.type); };
    let done = new Promise<void>(function (resolve) {
        failing.onclose = function (event) { events.push('close:' + event.code + ':' + event.wasClean); resolve(); };
    });
    wait(done);
    eq(failing.readyState, WebSocket.CLOSED);
    return events.join();
}
eq(failure('ws://127.0.0.1:1/'), 'error:error,close:1006:false', 'connection refused');
eq(failure('ws://127.0.0.1:' + port + '/not-a-socket'), 'error:error,close:1006:false', 'the handshake is refused');

// close() while connecting fails the connection
let abandoned = new WebSocket(url);
let abandonedEvents: string[] = [];
abandoned.addEventListener('open', function () { abandonedEvents.push('open'); });
abandoned.addEventListener('error', function () { abandonedEvents.push('error'); });
let abandonedClose = next<CloseEvent>(abandoned, 'close');
abandoned.close();
eq(abandoned.readyState, WebSocket.CLOSING);
eq(wait(abandonedClose).code, 1006);
wait(tp.setTimeout(200));
eq(abandonedEvents.join(), 'error', 'it never opens');

// ── several sockets at once keep their messages apart ──
let sockets = [new WebSocket(url), new WebSocket(url), new WebSocket(url)];
wait(Promise.all(sockets.map((s) => next(s, 'open'))));
let replies = sockets.map((s) => next<MessageEvent>(s, 'message'));
sockets.forEach((s, i) => s.send('socket' + i));
eq(wait(Promise.all(replies)).map((e) => e.data).join(), 'SOCKET0,SOCKET1,SOCKET2');
for (let s of sockets) s.close();
wait(Promise.all(sockets.map((s) => next(s, 'close'))));

// ── the events are plain DOM events ──
let ev = new MessageEvent('message', { data: 'd', origin: 'o' });
eq(ev.data + ev.origin, 'do');
let ce = new CloseEvent('close', { code: 1000, reason: 'r', wasClean: true });
eq(ce.code + ce.reason + ce.wasClean, '1000rtrue');
