<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# globals

## MediaError {#MediaError}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => {
    if (music.error instanceof MediaError) console.error(`media error ${music.error.code}`);
};
```

## Audio {#Audio}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.loop = true;
await music.play();
```

## require {#require}

```ts
const fs = require('fs');           // the same module as import fs from 'fs'
const { join } = require('path');
console.log(fs.readdirSync(join('/rom', 'bin')).length);
```

## console {#console}

```ts
console.log('to stdout');
console.error('to stderr');
```

## process {#process}

```ts
console.log(process.argv.slice(2), process.cwd(), process.env.PATH);
```

## setTimeout {#setTimeout}

```ts
const timer = setTimeout(() => console.log('three seconds later'), 3000);
process.stdin.once('data', () => clearTimeout(timer));
```

## clearTimeout {#clearTimeout}

```ts
const reminder = setTimeout(() => console.log('Refuel!'), 60_000);
clearTimeout(reminder);   // refuelled already
```

## setInterval {#setInterval}

```ts
let seconds = 0;
const clock = setInterval(() => {
    console.log(++seconds);
    if (seconds === 5) clearInterval(clock);
}, 1000);
```

## clearInterval {#clearInterval}

```ts
const poll = setInterval(() => console.log('checking …'), 500);
setTimeout(() => clearInterval(poll), 2000);
```

## setImmediate {#setImmediate}

```ts
setImmediate(() => console.log('second: after this turn of the loop'));
console.log('first');
```

## clearImmediate {#clearImmediate}

```ts
const job = setImmediate(() => console.log('never printed'));
clearImmediate(job);
```

## queueMicrotask {#queueMicrotask}

```ts
queueMicrotask(() => console.log('second: before any timer'));
console.log('first');
```

## TextEncoder {#TextEncoder}

```ts
const bytes = new TextEncoder().encode('Grüße');
console.log(bytes.length);   // 7: ü and ß take two bytes each
```

## TextDecoder {#TextDecoder}

```ts
import fs from 'fs';

const text = new TextDecoder().decode(fs.readFileSync('/home/notes.txt'));
console.log(text);
```

## btoa {#btoa}

```ts
const token = btoa('turtle:secret');   // Latin-1 text to base64
console.log(token);
```

## atob {#atob}

```ts
console.log(atob('dHVydGxlOnNlY3JldA=='));   // turtle:secret
```

## DOMException {#DOMException}

```ts
try {
    structuredClone(() => {});   // functions cannot be cloned
} catch (error) {
    if (error instanceof DOMException) console.error(error.name);   // DataCloneError
}
```

## DOMException.name {#DOMException.name}

```ts
const controller = new AbortController();
controller.abort();
console.log((controller.signal.reason as DOMException).name);   // AbortError
```

## DOMException.message {#DOMException.message}

```ts
const error = new DOMException('The download was stopped', 'AbortError');
console.log(error.message);
```

## DOMException.code {#DOMException.code}

```ts
const error = new DOMException('no', 'DataCloneError');
console.log(error.code);   // 25: the legacy code of the name
```

## Event {#Event}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => console.log(event.type));
target.dispatchEvent(new Event('ping'));
```

## Event.type {#Event.type}

```ts
const target = new EventTarget();
const log = (event: Event) => console.log(`got ${event.type}`);
target.addEventListener('open', log);
target.addEventListener('close', log);
target.dispatchEvent(new Event('close'));
```

## Event.target {#Event.target}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => console.log(event.target === target));   // true
target.dispatchEvent(new Event('ping'));
```

## Event.currentTarget {#Event.currentTarget}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => console.log(event.currentTarget === target));
target.dispatchEvent(new Event('ping'));
```

## Event.eventPhase {#Event.eventPhase}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => console.log(event.eventPhase));   // 2: at the target
target.dispatchEvent(new Event('ping'));
```

## Event.bubbles {#Event.bubbles}

```ts
const event = new Event('refuel', { cancelable: true });
console.log(event.bubbles);   // false unless asked for
```

## Event.cancelable {#Event.cancelable}

```ts
const event = new Event('refuel', { cancelable: true });
console.log(event.cancelable);   // true
```

## Event.composed {#Event.composed}

```ts
const event = new Event('refuel', { cancelable: true });
console.log(event.composed);   // false
```

## Event.defaultPrevented {#Event.defaultPrevented}

```ts
const target = new EventTarget();
target.addEventListener('quit', (event) => event.preventDefault());
const quit = new Event('quit', { cancelable: true });
target.dispatchEvent(quit);
console.log(quit.defaultPrevented ? 'someone said no' : 'quitting');
```

## Event.isTrusted {#Event.isTrusted}

```ts
const event = new Event('refuel', { cancelable: true });
console.log(event.isTrusted);   // false: made by a program
```

## Event.timeStamp {#Event.timeStamp}

```ts
const event = new Event('refuel', { cancelable: true });
console.log(`made ${event.timeStamp.toFixed(1)} ms after the program started`);
```

## Event.composedPath {#Event.composedPath}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => console.log(event.composedPath().length));   // 1
target.dispatchEvent(new Event('ping'));
```

## Event.preventDefault {#Event.preventDefault}

```ts
const target = new EventTarget();
target.addEventListener('close', (event) => {
    if (process.env.KEEP_OPEN) event.preventDefault();
});
const allowed = target.dispatchEvent(new Event('close', { cancelable: true }));   // false when prevented
console.log(allowed);
```

## Event.stopPropagation {#Event.stopPropagation}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => event.stopPropagation());
target.dispatchEvent(new Event('ping'));
```

## Event.stopImmediatePropagation {#Event.stopImmediatePropagation}

```ts
const target = new EventTarget();
target.addEventListener('ping', (event) => event.stopImmediatePropagation());
target.addEventListener('ping', () => console.log('never runs'));
target.dispatchEvent(new Event('ping'));
```

## CustomEvent {#CustomEvent}

```ts
const target = new EventTarget();
target.addEventListener('progress', (event) => {
    console.log(`${(event as CustomEvent<number>).detail} %`);
});
target.dispatchEvent(new CustomEvent('progress', { detail: 40 }));
```

## CustomEvent.detail {#CustomEvent.detail}

```ts
const found = new CustomEvent('found', { detail: { ore: 'diamond', y: -58 } });
console.log(found.detail.ore);
```

## EventTarget {#EventTarget}

```ts
class Miner extends EventTarget {
    dig(): void {
        this.dispatchEvent(new CustomEvent('ore', { detail: 'minecraft:coal_ore' }));
    }
}
const miner = new Miner();
miner.addEventListener('ore', (event) => console.log((event as CustomEvent<string>).detail));
miner.dig();
```

## EventTarget.addEventListener {#EventTarget.addEventListener}

```ts
const target = new EventTarget();
target.addEventListener('ready', () => console.log('ready once'), { once: true });
target.dispatchEvent(new Event('ready'));
target.dispatchEvent(new Event('ready'));   // no output
```

## EventTarget.removeEventListener {#EventTarget.removeEventListener}

```ts
const target = new EventTarget();
const onTick = () => console.log('tick');
target.addEventListener('tick', onTick);
target.removeEventListener('tick', onTick);
```

## EventTarget.dispatchEvent {#EventTarget.dispatchEvent}

```ts
const target = new EventTarget();
target.addEventListener('save', () => console.log('saving'));
target.dispatchEvent(new Event('save'));
```

## AbortSignal {#AbortSignal}

```ts
const signal = AbortSignal.timeout(5000);   // aborts itself after 5 seconds
const response = await fetch('https://example.com/', { signal });
console.log(response.status);
```

## AbortSignal.aborted {#AbortSignal.aborted}

```ts
const controller = new AbortController();
process.stdin.once('data', () => controller.abort());
const timer = setInterval(() => {
    if (controller.signal.aborted) clearInterval(timer);
    else console.log('working …');
}, 1000);
```

## AbortSignal.reason {#AbortSignal.reason}

```ts
const controller = new AbortController();
controller.abort(new Error('the user pressed Enter'));
console.log(controller.signal.reason.message);
```

## AbortSignal.onabort {#AbortSignal.onabort}

```ts
const controller = new AbortController();
controller.signal.onabort = () => console.log('stopped');
controller.abort();
```

## AbortSignal.throwIfAborted {#AbortSignal.throwIfAborted}

```ts
async function digAll(signal: AbortSignal): Promise<void> {
    for (let layer = 0; layer < 10; layer++) {
        signal.throwIfAborted();   // stops between layers
        await new Promise((resolve) => setTimeout(resolve, 100));
    }
}
await digAll(AbortSignal.timeout(500)).catch((error) => console.error(error.name));   // TimeoutError
```

## AbortSignal.addEventListener {#AbortSignal.addEventListener}

```ts
const controller = new AbortController();
controller.signal.addEventListener('abort', () => console.log('cleaning up'), { once: true });
controller.abort();
```

## AbortController {#AbortController}

```ts
const controller = new AbortController();
process.stdin.once('data', () => controller.abort());   // Enter cancels
try {
    const response = await fetch('https://example.com/big-file', { signal: controller.signal });
    console.log((await response.text()).length);
} catch (error) {
    console.error((error as Error).name);   // AbortError
}
```

## AbortController.signal {#AbortController.signal}

```ts
const controller = new AbortController();
setTimeout(() => controller.abort(), 2000);
await fetch('https://example.com/', { signal: controller.signal }).catch(() => console.log('took too long'));
```

## AbortController.abort {#AbortController.abort}

```ts
const controller = new AbortController();
controller.signal.addEventListener('abort', () => console.log(controller.signal.reason));
controller.abort('no longer needed');
```

## URLSearchParams {#URLSearchParams}

```ts
const query = new URLSearchParams({ q: 'diamond pickaxe', page: '2' });
console.log(`https://example.com/search?${query}`);
```

## URLSearchParams.size {#URLSearchParams.size}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
console.log(params.size);   // 3
```

## URLSearchParams.append {#URLSearchParams.append}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.append('ore', 'coal');
console.log(params.getAll('ore'));   // ['iron', 'gold', 'coal']
```

## URLSearchParams.delete {#URLSearchParams.delete}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.delete('ore', 'gold');   // only that value
console.log(params.toString());
```

## URLSearchParams.get {#URLSearchParams.get}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
const depth = Number(params.get('depth') ?? 32);
console.log(depth);
```

## URLSearchParams.getAll {#URLSearchParams.getAll}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
console.log(params.getAll('ore'));   // ['iron', 'gold']
```

## URLSearchParams.has {#URLSearchParams.has}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
if (!params.has('depth')) console.log('no depth given');
```

## URLSearchParams.set {#URLSearchParams.set}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.set('depth', '20');   // replaces every value of the name
```

## URLSearchParams.sort {#URLSearchParams.sort}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.sort();
console.log(params.toString());   // depth=12&ore=iron&ore=gold
```

## URLSearchParams.forEach {#URLSearchParams.forEach}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.forEach((value, name) => console.log(`${name} = ${value}`));
```

## URLSearchParams.keys {#URLSearchParams.keys}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
console.log([...new Set(params.keys())]);   // ['ore', 'depth']
```

## URLSearchParams.values {#URLSearchParams.values}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
console.log([...params.values()]);
```

## URLSearchParams.entries {#URLSearchParams.entries}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
for (const [name, value] of params.entries()) console.log(name, value);
```

## URLSearchParams.toString {#URLSearchParams.toString}

```ts
const params = new URLSearchParams('ore=iron&ore=gold&depth=12');
params.set('note', 'a b&c');
console.log(params.toString());   // spaces as +, & escaped
```

## URL {#URL}

```ts
const api = new URL('/v1/items', 'https://example.com');
api.searchParams.set('limit', '10');
const response = await fetch(api);
console.log(response.status);
```

## URL.href {#URL.href}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.href);
```

## URL.origin {#URL.origin}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.origin);   // https://example.com:8080
```

## URL.protocol {#URL.protocol}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
if (url.protocol !== 'https:') console.warn('not encrypted');
```

## URL.username {#URL.username}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.username);   // user
```

## URL.password {#URL.password}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
url.password = '';   // drop it before logging
console.log(url.href);
```

## URL.host {#URL.host}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.host);   // example.com:8080
```

## URL.hostname {#URL.hostname}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.hostname);   // example.com
```

## URL.port {#URL.port}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.port || 'default port');
```

## URL.pathname {#URL.pathname}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.pathname.split('/').filter(Boolean));   // ['api', 'items']
```

## URL.search {#URL.search}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.search);   // ?id=3&sort=name
```

## URL.searchParams {#URL.searchParams}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.searchParams.get('id'));   // 3
```

## URL.hash {#URL.hash}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(url.hash);   // #top
```

## URL.toString {#URL.toString}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(`${url}`);
```

## URL.toJSON {#URL.toJSON}

```ts
const url = new URL('https://user:secret@example.com:8080/api/items?id=3&sort=name#top');
console.log(JSON.stringify({ source: url }));
```

## structuredClone {#structuredClone}

```ts
const plan = { layers: [1, 2, 3], start: new Date() };
const copy = structuredClone(plan);   // a deep copy
copy.layers.push(4);
console.log(plan.layers.length);   // 3
```


## Headers {#Headers}

```ts
const headers = new Headers();
headers.set('Authorization', `Bearer ${process.env.TOKEN ?? ''}`);
const response = await fetch('https://example.com/api/me', { headers });
console.log(response.status);
```

## Headers.append {#Headers.append}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
headers.append('Accept', 'text/plain');   // a second value
console.log(headers.get('Accept'));   // application/json, text/plain
```

## Headers.delete {#Headers.delete}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
headers.delete('Accept');
```

## Headers.get {#Headers.get}

```ts
const response = await fetch('https://example.com/');
console.log(response.headers.get('content-type'));   // names ignore case
```

## Headers.getSetCookie {#Headers.getSetCookie}

```ts
const response = await fetch('https://example.com/login', { method: 'POST' });
for (const cookie of response.headers.getSetCookie()) console.log(cookie);
```

## Headers.has {#Headers.has}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
if (!headers.has('User-Agent')) headers.set('User-Agent', 'my-turtle/1.0');
```

## Headers.set {#Headers.set}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
headers.set('Content-Type', 'text/plain');   // replaces
```

## Headers.forEach {#Headers.forEach}

```ts
const response = await fetch('https://example.com/api/status');
response.headers.forEach((value, name) => console.log(`${name}: ${value}`));
```

## Headers.keys {#Headers.keys}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
console.log([...headers.keys()]);   // lower case, sorted
```

## Headers.values {#Headers.values}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
console.log([...headers.values()]);
```

## Headers.entries {#Headers.entries}

```ts
const headers = new Headers({ 'Content-Type': 'application/json', Accept: 'application/json' });
console.log(Object.fromEntries(headers.entries()));
```

## Request {#Request}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
const response = await fetch(request);
console.log(response.status);
```

## Request.method {#Request.method}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
console.log(request.method);   // POST
```

## Request.url {#Request.url}

```ts
const request = new Request(new URL('/api/jobs?limit=5', 'https://example.com'));
console.log(request.url);   // https://example.com/api/jobs?limit=5
```

## Request.headers {#Request.headers}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
request.headers.set('Content-Type', 'application/json');
```

## Request.redirect {#Request.redirect}

```ts
const request = new Request('https://example.com/old', { redirect: 'error' });
console.log(request.redirect);
```

## Request.signal {#Request.signal}

```ts
const request = new Request('https://example.com/', { signal: AbortSignal.timeout(3000) });
console.log(request.signal.aborted);
```

## Request.clone {#Request.clone}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
const retry = request.clone();   // the body can be read once per copy
await fetch(request).catch(() => fetch(retry));
```

## Request.bodyUsed {#Request.bodyUsed}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
await request.text();
console.log(request.bodyUsed);   // true
```

## Request.arrayBuffer {#Request.arrayBuffer}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
console.log((await request.arrayBuffer()).byteLength);
```

## Request.bytes {#Request.bytes}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
const body = await request.bytes();
console.log(body.length);
```

## Request.json {#Request.json}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
const { job } = await request.json();
console.log(job);   // dig
```

## Request.text {#Request.text}

```ts
const request = new Request('https://example.com/api/jobs', { method: 'POST', body: JSON.stringify({ job: 'dig' }) });
console.log(await request.text());
```

## Response {#Response}

```ts
const response = new Response(JSON.stringify({ ok: true }), { status: 200, headers: { 'Content-Type': 'application/json' } });
console.log(await response.json());
```

## Response.type {#Response.type}

```ts
const response = await fetch('https://example.com/api/status');
console.log(response.type);   // basic
```

## Response.url {#Response.url}

```ts
const response = await fetch('https://example.com/api/status');
console.log(response.url);   // the URL that was asked for
```

## Response.redirected {#Response.redirected}

```ts
const response = await fetch('https://example.com/api/status');
console.log(response.redirected);   // false: redirects are followed without notice
```

## Response.status {#Response.status}

```ts
const response = await fetch('https://example.com/api/status');
if (response.status === 404) console.error('no such page');
```

## Response.ok {#Response.ok}

```ts
const response = await fetch('https://example.com/api/status');
if (!response.ok) throw new Error(`HTTP ${response.status}`);
console.log(await response.json());
```

## Response.statusText {#Response.statusText}

```ts
const response = await fetch('https://example.com/api/status');
console.log(`${response.status} ${response.statusText}`);   // 200 OK
```

## Response.headers {#Response.headers}

```ts
const response = await fetch('https://example.com/api/status');
console.log(response.headers.get('content-length'));
```

## Response.clone {#Response.clone}

```ts
const response = await fetch('https://example.com/api/status');
const copy = response.clone();
console.log(await response.text(), (await copy.bytes()).length);
```

## Response.bodyUsed {#Response.bodyUsed}

```ts
const response = await fetch('https://example.com/api/status');
await response.text();
console.log(response.bodyUsed);   // true: the body can be read once
```

## Response.arrayBuffer {#Response.arrayBuffer}

```ts
const response = await fetch('https://example.com/music/theme.dfpwm');
const audio = new Audio();
audio.srcObject = await response.arrayBuffer();
await audio.play();
```

## Response.bytes {#Response.bytes}

```ts
import fs from 'fs';

const response = await fetch('https://example.com/programs/miner.js');
fs.writeFileSync('/home/miner.js', await response.bytes());
```

## Response.json {#Response.json}

```ts
const response = await fetch('https://example.com/api/weather');
const { temperature } = await response.json();
console.log(`${temperature} °C`);
```

## Response.text {#Response.text}

```ts
const response = await fetch('https://example.com/api/status');
console.log(await response.text());
```

## fetch {#fetch}

```ts
const response = await fetch('https://example.com/api/jobs', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ turtle: process.env.HOSTNAME, job: 'done' }),
});
console.log(response.ok ? 'reported' : `failed: ${response.status}`);
```

## MessageEvent {#MessageEvent}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event: MessageEvent) => console.log(event.data);
```

## MessageEvent.data {#MessageEvent.data}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event) => {
    const message = JSON.parse(String(event.data)) as { from: string; text: string };
    console.log(`<${message.from}> ${message.text}`);
};
```

## MessageEvent.origin {#MessageEvent.origin}

```ts
const event = new MessageEvent('message', { data: 'hi', origin: 'wss://example.com' });
console.log(event.origin);   // a socket's own messages leave it empty
```

## MessageEvent.lastEventId {#MessageEvent.lastEventId}

```ts
const event = new MessageEvent('message', { data: 'hi', lastEventId: '7' });
console.log(event.lastEventId);
```

## MessageEvent.source {#MessageEvent.source}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event) => console.log(event.source);   // null
```

## MessageEvent.ports {#MessageEvent.ports}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event) => console.log(event.ports.length);   // 0
```

## CloseEvent {#CloseEvent}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = (event: CloseEvent) => console.log(`closed: ${event.code} ${event.reason}`);
```

## CloseEvent.wasClean {#CloseEvent.wasClean}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = (event) => {
    if (!event.wasClean) setTimeout(() => console.log('reconnecting …'), 5000);
};
```

## CloseEvent.code {#CloseEvent.code}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = (event) => console.log(event.code === 1000 ? 'normal close' : `code ${event.code}`);
```

## CloseEvent.reason {#CloseEvent.reason}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = (event) => console.log(event.reason || '(no reason)');
```

## WebSocket {#WebSocket}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => socket.send(JSON.stringify({ hello: process.env.HOSTNAME }));
socket.onmessage = (event) => console.log(event.data);
process.stdin.on('data', (line) => socket.send(line.trim()));
```

## WebSocket.url {#WebSocket.url}

```ts
const socket = new WebSocket('wss://example.com/chat');
console.log(socket.url);
```

## WebSocket.readyState {#WebSocket.readyState}

```ts
const socket = new WebSocket('wss://example.com/chat');
setInterval(() => {
    if (socket.readyState === WebSocket.OPEN) socket.send('ping');
}, 10_000);
```

## WebSocket.bufferedAmount {#WebSocket.bufferedAmount}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => {
    socket.send('x'.repeat(100_000));
    console.log(`${socket.bufferedAmount} bytes still queued`);
};
```

## WebSocket.extensions {#WebSocket.extensions}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => console.log(JSON.stringify(socket.extensions));
```

## WebSocket.protocol {#WebSocket.protocol}

```ts
const socket = new WebSocket('wss://example.com/chat', ['chat.v2', 'chat.v1']);
socket.onopen = () => console.log(`speaking ${socket.protocol}`);
```

## WebSocket.binaryType {#WebSocket.binaryType}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event) => {
    if (event.data instanceof ArrayBuffer) console.log(`${event.data.byteLength} bytes`);   // binaryType is 'arraybuffer'
};
```

## WebSocket.onclose {#WebSocket.onclose}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = () => process.exit(0);
```

## WebSocket.onerror {#WebSocket.onerror}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onerror = () => console.error('connection failed');
```

## WebSocket.onmessage {#WebSocket.onmessage}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onmessage = (event) => console.log(`server: ${event.data}`);
```

## WebSocket.onopen {#WebSocket.onopen}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => socket.send('hello');
```

## WebSocket.send {#WebSocket.send}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => {
    socket.send('text');
    socket.send(new TextEncoder().encode('bytes'));
};
```

## WebSocket.close {#WebSocket.close}

```ts
const socket = new WebSocket('wss://example.com/chat');
process.on('exit', () => socket.close(1000, 'bye'));
```

## WebSocket.CONNECTING {#WebSocket.CONNECTING}

```ts
const socket = new WebSocket('wss://example.com/chat');
console.log(socket.readyState === WebSocket.CONNECTING);   // true right after new
```

## WebSocket.OPEN {#WebSocket.OPEN}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onopen = () => console.log(socket.readyState === WebSocket.OPEN);
```

## WebSocket.CLOSING {#WebSocket.CLOSING}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.close();
console.log(socket.readyState === WebSocket.CLOSING || socket.readyState === WebSocket.CLOSED);
```

## WebSocket.CLOSED {#WebSocket.CLOSED}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.onclose = () => console.log(socket.readyState === WebSocket.CLOSED);
```

## WebSocket.addEventListener {#WebSocket.addEventListener}

```ts
const socket = new WebSocket('wss://example.com/chat');
socket.addEventListener('message', (event) => console.log(event.data));
socket.addEventListener('close', () => console.log('closed'), { once: true });
```

## EventListenerObject.handleEvent {#EventListenerObject.handleEvent}

```ts
const counter = {
    count: 0,
    handleEvent(event: Event): void {
        this.count++;
        console.log(`${event.type} #${this.count}`);
    },
};
const target = new EventTarget();
target.addEventListener('tick', counter);   // an object with handleEvent works as a listener
target.dispatchEvent(new Event('tick'));
```

