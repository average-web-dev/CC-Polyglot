// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Headers, Request, Response and fetch (#67, 17.9). The network part runs against the test HTTP server of the core
// HTTP tests; its port is in /server.js. Run by WebGlobalsHttpTest.

import * as prelude from './prelude';
import tp from 'timers/promises';

const eq = prelude.eq, throws = prelude.throws;

async function rejection(promise: Promise<unknown>): Promise<any> {
    try {
        await promise;
    } catch (e) {
        return e;
    }
    assert(false, 'expected a rejection');
}

const { port } = require('/server.js') as { port: number };
const base = 'http://127.0.0.1:' + port;

// ── Headers ──
let headers = new Headers({ 'Content-Type': 'text/plain', 'X-A': '1' });
eq(headers.get('content-type'), 'text/plain');
eq(headers.get('CONTENT-TYPE'), 'text/plain', 'names are case-insensitive');
eq(headers.get('missing'), null);
eq(headers.has('x-a'), true);
headers.append('x-a', '2');
eq(headers.get('X-A'), '1, 2', 'values of one name are joined');
headers.set('x-a', ' padded ');
eq(headers.get('x-a'), 'padded', 'values are trimmed');
headers.delete('X-A');
eq(headers.has('x-a'), false);
headers.append('Set-Cookie', 'a=1');
headers.append('Set-Cookie', 'b=2');
eq(headers.get('set-cookie'), 'a=1, b=2');
eq(headers.getSetCookie().join('|'), 'a=1|b=2');
headers.append('Accept', 'x');
eq(Array.from(headers).map((pair) => pair.join(':')).join(), 'accept:x,content-type:text/plain,set-cookie:a=1,set-cookie:b=2', 'sorted, lower-case, Set-Cookie not combined');
eq(Array.from(headers.keys()).join(), 'accept,content-type,set-cookie,set-cookie');
let seen: string[] = [];
headers.forEach(function (value, name) { seen.push(name); });
eq(seen.join(), 'accept,content-type,set-cookie,set-cookie');
eq(new Headers([['a', '1'], ['A', '2']]).get('a'), '1, 2');
eq(new Headers(headers).get('accept'), 'x', 'from another Headers');
eq(new Headers(headers) === headers, false);
throws(function () { new Headers({ 'bad name': 'x' }); });
throws(function () { new Headers({ x: 'bad\nvalue' }); });
throws(function () { new Headers({ x: 'caf€' }); });
throws(function () { new Headers([['only name']] as any); });
throws(function () { (headers as any).append('x'); });
eq(Object.prototype.toString.call(headers), '[object Headers]');

// ── Response ──
let response = new Response('héllo');
eq(response.status, 200);
eq(response.ok, true);
eq(response.statusText, '');
eq(response.type, 'default');
eq(response.url, '');
eq(response.redirected, false);
eq(response.headers.get('content-type'), 'text/plain;charset=UTF-8');
eq(response.bodyUsed, false);
eq((await response.text()), 'héllo');
eq(response.bodyUsed, true);
eq((await rejection(response.text())) instanceof TypeError, true, 'a body can only be read once');
eq((await rejection(response.json())) instanceof TypeError, true);

eq((await new Response(new Uint8Array([104, 105])).text()), 'hi');
eq((await new Response(new Uint8Array([104, 105]).buffer).text()), 'hi');
let bytes = (await new Response('abc').bytes());
eq(bytes.constructor, Uint8Array);
eq(Array.from(bytes).join(), '97,98,99');
let buffer = (await new Response('abc').arrayBuffer());
eq(buffer.byteLength, 3);
eq(new Response(new Uint8Array([1])).headers.has('content-type'), false, 'no default type for bytes');
eq((await new Response(new URLSearchParams({ a: 'b c' })).text()), 'a=b+c');
eq(new Response(new URLSearchParams()).headers.get('content-type'), 'application/x-www-form-urlencoded;charset=UTF-8');
eq((await new Response().text()), '', 'no body is an empty body');
eq((await new Response('﻿bom').text()), 'bom', 'the BOM is dropped');
eq(JSON.stringify((await new Response('{"a":[1,2]}').json())), '{"a":[1,2]}');
eq((await rejection(new Response('not json').json())) instanceof SyntaxError, true);

let custom = new Response('x', { status: 404, statusText: 'Nope', headers: { 'X-Y': 'z', 'content-type': 'text/x' } });
eq(custom.status, 404);
eq(custom.ok, false);
eq(custom.statusText, 'Nope');
eq(custom.headers.get('x-y'), 'z');
eq(custom.headers.get('content-type'), 'text/x', 'an explicit type wins');
throws(function () { new Response('x', { status: 99 }); });
throws(function () { new Response('x', { status: 600 }); });
eq(throws(function () { new Response('x', { status: 600 }); }) instanceof RangeError, true);
throws(function () { new Response('x', { status: 204 }); });
throws(function () { new Response('x', { statusText: 'bad\nphrase' }); });

let jsonResponse = Response.json({ a: 1 }, { status: 201 });
eq(jsonResponse.status, 201);
eq(jsonResponse.headers.get('content-type'), 'application/json');
eq((await jsonResponse.text()), '{"a":1}');
let errorResponse = Response.error();
eq(errorResponse.type, 'error');
eq(errorResponse.status, 0);
eq(errorResponse.ok, false);
throws(function () { errorResponse.headers.set('a', 'b'); });
let redirect = Response.redirect('http://a/b', 301);
eq(redirect.status, 301);
eq(redirect.headers.get('location'), 'http://a/b');
throws(function () { Response.redirect('http://a/b', 200); });

let original = new Response('copy me', { status: 202 });
let cloned = original.clone();
eq((await original.text()), 'copy me');
eq((await cloned.text()), 'copy me', 'both clones can be read');
eq(cloned.status, 202);
throws(function () { original.clone(); }, undefined, 'a used body cannot be cloned');

// ── Request ──
let request = new Request('http://example.com/a?b#c', { method: 'post', headers: { A: 'b' }, body: 'data' });
eq(request.url, 'http://example.com/a?b', 'the fragment is dropped');
eq(request.method, 'POST', 'standard methods are upper-cased');
eq(new Request('http://x/', { method: 'patch' }).method, 'patch', 'others are kept');
eq(request.headers.get('a'), 'b');
eq(request.headers.get('content-type'), 'text/plain;charset=UTF-8');
eq(request.redirect, 'follow');
eq(request.signal.aborted, false);
eq((await request.text()), 'data');
let requestClone = new Request('http://x/', { method: 'PUT', body: new Uint8Array([1, 2]) }).clone();
eq(Array.from((await requestClone.bytes())).join(), '1,2');
eq(new Request(new URL('http://u/p')).url, 'http://u/p');
eq(new Request(new Request('http://a/'), { method: 'DELETE' }).method, 'DELETE', 'a Request as input, init wins');
throws(function () { new Request('/relative'); });
throws(function () { new Request('http://x/', { method: 'GET', body: 'x' }); });
throws(function () { new Request('http://x/', { method: 'HEAD', body: 'x' }); });
throws(function () { new Request('http://x/', { method: 'CONNECT' }); });
throws(function () { new Request('http://x/', { method: 'bad method' }); });
throws(function () { new Request('http://u:p@x/'); });
throws(function () { new Request('http://x/', { redirect: 'bounce' as any }); });
throws(function () { new Request('http://x/', { signal: {} as any }); });
let ctl = new AbortController();
eq(new Request('http://x/', { signal: ctl.signal }).signal, ctl.signal);

// ── fetch: argument and network errors ──
eq((await rejection(fetch('not a url'))) instanceof TypeError, true);
let failed = (await rejection(fetch('ftp://127.0.0.1/')));
eq(failed instanceof TypeError, true, 'a request that cannot be made is a TypeError');
eq(failed.message, 'fetch failed');
eq(failed.cause instanceof Error, true);
failed = (await rejection(fetch('http://127.0.0.1:1/')));
eq(failed instanceof TypeError && failed.message, 'fetch failed', 'connection refused');
assert(typeof failed.cause.message === 'string' && failed.cause.message.length > 0, 'the cause says why');
eq((await rejection(fetch(base + '/', { method: 'GET', body: 'x' }))) instanceof TypeError, true);

// ── fetch: responses ──
let res = (await fetch(base + '/'));
eq(res.status, 200);
eq(res.ok, true);
eq(res.statusText, 'OK');
eq(res.type, 'basic');
eq(res.url, base + '/');
eq(res.redirected, false);
eq((await res.text()), 'Hello, world!');
eq(res.bodyUsed, true);
throws(function () { res.headers.set('a', 'b'); }, undefined, 'the headers of a response are immutable');

// A header sent twice stays two: Set-Cookie's values cannot be joined (an Expires has a comma).
res = (await fetch(base + '/cookies'));
eq(res.headers.getSetCookie().join('|'), 'a=1; Expires=Wed, 21 Oct 2026 07:28:00 GMT|b=2');

res = (await fetch(new URL(base + '/json')));
eq(res.headers.get('content-type'), 'application/json');
let data = (await res.json()) as any;
eq(data.hello, 'world');
eq(data.list.join(), '1,2,3');

res = (await fetch(new Request(base + '/')));
eq(Array.from((await res.bytes())).length, 13);
eq((await (await fetch(base + '/')).arrayBuffer()).byteLength, 13);

// error statuses are responses, not errors
res = (await fetch(base + '/status/404'));
eq(res.status, 404);
eq(res.ok, false);
eq(res.statusText, 'Not Found');
eq((await res.text()), 'nothing here');
res = (await fetch(base + '/status/500'));
eq(res.status, 500);
eq((await res.text()), 'broken');
res = (await fetch(base + '/status/201'));
eq(res.status, 201);
eq(res.ok, true);

// redirects
eq((await (await fetch(base + '/redirect')).text()), 'Hello, world!', 'followed by default');
res = (await fetch(base + '/redirect', { redirect: 'manual' }));
eq(res.status, 302, 'manual: the redirect is the response');
eq(res.headers.get('location'), '/');
eq((await rejection(fetch(base + '/redirect', { redirect: 'error' }))) instanceof TypeError, true, 'error: a redirect rejects');

// what the server received
async function info(response: Response): Promise<{ method: string; headers: Record<string, string>; body: string }> {
    return (await response.json()) as any;
}
let seenByServer = (await info((await fetch(base + '/info', { headers: { 'X-Custom': 'yes', Accept: 'text/x' } }))));
eq(seenByServer.method, 'GET');
eq(seenByServer.headers['x-custom'], 'yes');
eq(seenByServer.headers['accept'], 'text/x');
assert(typeof seenByServer.headers['user-agent'] === 'string', 'a User-Agent is sent');
eq(seenByServer.body, '');

seenByServer = (await info((await fetch(base + '/info', { method: 'POST', body: 'héllo' }))));
eq(seenByServer.method, 'POST');
eq(seenByServer.body, 'héllo');
eq(seenByServer.headers['content-type'], 'text/plain;charset=UTF-8');
seenByServer = (await info((await fetch(base + '/info', { method: 'PUT', body: new URLSearchParams({ a: '1' }) }))));
eq(seenByServer.method, 'PUT');
eq(seenByServer.body, 'a=1');
eq(seenByServer.headers['content-type'], 'application/x-www-form-urlencoded;charset=UTF-8');
seenByServer = (await info((await fetch(base + '/info', { method: 'POST', body: new Uint8Array([104, 105]), headers: { 'content-type': 'application/x-thing' } }))));
eq(seenByServer.body, 'hi');
eq(seenByServer.headers['content-type'], 'application/x-thing');
seenByServer = (await info((await fetch(base + '/info', { method: 'DELETE' }))));
eq(seenByServer.method, 'DELETE');
seenByServer = (await info((await fetch(new Request(base + '/info', { method: 'PATCH', body: 'p' })))));
eq(seenByServer.method, 'PATCH');
eq(seenByServer.body, 'p');

// a request body is consumed by the fetch
let used = new Request(base + '/info', { method: 'POST', body: 'once' });
await fetch(used);
eq(used.bodyUsed, true);

// two concurrent requests to one URL resolve independently
let both = (await Promise.all([fetch(base + '/seq'), fetch(base + '/seq')]));
let numbers: string[] = [];
for (let r of both) numbers.push((await r.text()));
eq(numbers.slice().sort().join(), '1,2', 'each request got its own response');
let many = (await Promise.all([1, 2, 3, 4, 5].map((n) => fetch(base + '/info', { method: 'POST', body: 'n' + n }))));
let bodies: string[] = [];
for (let r of many) bodies.push((await info(r)).body);
eq(bodies.join(), 'n1,n2,n3,n4,n5', 'responses stay with their requests');

// ── fetch: abort ──
let before = new AbortController();
before.abort();
let aborted = (await rejection(fetch(base + '/seq', { signal: before.signal })));
eq(aborted instanceof DOMException && aborted.name, 'AbortError', 'aborted before: rejects with the reason');
eq((await rejection(fetch(base + '/seq', { signal: AbortSignal.abort('custom') }))), 'custom');

let during = new AbortController();
let hanging = fetch(base + '/hang', { signal: during.signal });
setTimeout(function () { during.abort(); }, 300);
aborted = (await rejection(hanging));
eq(aborted.name, 'AbortError', 'aborted during the request');
let withReason = new AbortController();
hanging = fetch(base + '/hang', { signal: withReason.signal });
setTimeout(function () { withReason.abort(new Error('give up')); }, 200);
eq((await rejection(hanging)).message, 'give up');
let timedOut = (await rejection(fetch(base + '/hang', { signal: AbortSignal.timeout(300) })));
eq(timedOut.name, 'TimeoutError');

// a request that was aborted does not disturb the next ones
eq((await (await fetch(base + '/')).text()), 'Hello, world!');

// ── bodies that are not there are never used up ──
let bodiless = new Request(base + '/');
await fetch(bodiless);
eq(bodiless.bodyUsed, false);
eq((await (await fetch(bodiless)).text()), 'Hello, world!', 'a Request without a body can be fetched again');
let empty = (await fetch(base + '/status/201').then(function (r) { return new Response(null, { status: r.status }); }));
eq((await empty.text()), '');
eq((await empty.text()), '', 'an empty body can be read again');
eq(empty.bodyUsed, false);
eq(empty.clone().status, 201);
let withBody = new Request(base + '/info', { method: 'POST', body: 'x' });
await fetch(withBody);
eq((await rejection(fetch(withBody))) instanceof TypeError, true, 'a body that was sent cannot be sent again');
