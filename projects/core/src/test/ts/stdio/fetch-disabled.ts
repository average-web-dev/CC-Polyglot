// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// With HTTP turned off for the computer (no internal/http), fetch rejects with a TypeError and a WebSocket fails to
// connect. Run by WebGlobalsHttpTest.

import * as prelude from './prelude';
import asyncMod from 'async';

const eq = prelude.eq;

function wait<T>(promise: Promise<T>): T { return asyncMod.unwrap(promise) as T; }

let thrown: any;
try {
    wait(fetch('http://127.0.0.1:1/'));
} catch (e) {
    thrown = e;
}
eq(thrown instanceof TypeError, true, 'fetch rejects with a TypeError');
eq(thrown.message, 'fetch failed');
eq(thrown.cause instanceof Error, true);

let socket = new WebSocket('ws://127.0.0.1:1/');
let events: string[] = [];
socket.onerror = function () { events.push('error'); };
wait(new Promise<void>(function (resolve) {
    socket.onclose = function (event) { events.push('close:' + event.code); resolve(); };
}));
eq(events.join(), 'error,close:1006');
eq(socket.readyState, WebSocket.CLOSED);
