---
module: globals
group: Globals
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# globals

What every program has without loading a module, as in Node.js and a browser: loading modules, the program's process
and console, timers, and the web standards (`fetch` and HTTP messages, WebSockets, URLs, text encoding, base64,
structured copies, events and abort signals, errors). They are made the first time a program uses them.

There is no function that prints a line besides the console, and no global sleep: a program waits with the `system`
module or the promise flavour of `timers`.

## MediaError {#MediaError}

The same as [`MediaError` of the `audio` module](./audio.md#MediaError).

## Audio {#Audio}

The same as [`Audio` of the `audio` module](./audio/Audio.md).

## require {#require}

Loads a module by name: a module of the ROM (`fs`, `turtle`, …), a file by path (relative to the module that loads
it), or a module found on the module path (`/rom/lib`). A module is loaded once and then shared. Loading the native
`internal/…` modules is meant for the ROM's own libraries; programs use the public modules around them.

## console {#console}

The same as [the `console` module](./console.md).

## module {#module}

The module being loaded, in a module written in the CommonJS style: its file name, its loaded state and its exports.
The ROM and its programs use the ES module syntax instead.

## exports {#exports}

The exports of the module being loaded, in the CommonJS style.

## process {#process}

The same as [the `process` module](./process.md).

## setTimeout {#setTimeout}

The same as [`setTimeout` of the `timers` module](./timers.md#setTimeout).

## clearTimeout {#clearTimeout}

The same as [`clearTimeout` of the `timers` module](./timers.md#clearTimeout).

## setInterval {#setInterval}

The same as [`setInterval` of the `timers` module](./timers.md#setInterval).

## clearInterval {#clearInterval}

The same as [`clearInterval` of the `timers` module](./timers.md#clearInterval).

## setImmediate {#setImmediate}

The same as [`setImmediate` of the `timers` module](./timers.md#setImmediate).

## clearImmediate {#clearImmediate}

The same as [`clearImmediate` of the `timers` module](./timers.md#clearImmediate).

## queueMicrotask {#queueMicrotask}

Runs a function as a microtask: once the code running now is done, before anything else (as a promise reaction).

## TextEncoder {#TextEncoder}

The same as [`TextEncoder` of the `util` module](./util.md#TextEncoder).

## TextDecoder {#TextDecoder}

The same as [`TextDecoder` of the `util` module](./util.md#TextDecoder). It decodes UTF-8, Latin-1 and windows-1252
(and their other names, as the Encoding Standard reads them); another encoding is a `RangeError`.

## btoa {#btoa}

The base64 encoding of a "binary string", text whose every code unit is below 256. Fails with `InvalidCharacterError`
otherwise.

## atob {#atob}

The binary string of a base64 text. Spaces are ignored and padding is optional; text that is not base64 fails with
`InvalidCharacterError`.

## DOMException {#DOMException}

The error of the web standards: a message and a name that says what kind of error it is (`AbortError`,
`TimeoutError`, `DataCloneError`, …).

## DOMException.name {#DOMException.name}

The kind of error: `AbortError`, `NotSupportedError`, `InvalidStateError`, …

## DOMException.message {#DOMException.message}

What went wrong, in words.

## DOMException.code {#DOMException.code}

The old number of the kind of error (20 for `AbortError`), 0 for kinds without one.

## CustomEvent {#CustomEvent}

An event that carries a value of the program's own.

## CustomEvent.detail {#CustomEvent.detail}

The value the event carries.

## EventTarget {#EventTarget}

An object events are dispatched to, as in a browser. An error of a listener does not stop the other listeners: it is
reported afterwards and ends the program, as an error nobody handles does.

## EventTarget.addEventListener {#EventTarget.addEventListener}

Calls a function (or an object's `handleEvent`) for every event of a type; optionally once, or until a signal aborts.
A function added twice is called once.

## EventTarget.removeEventListener {#EventTarget.removeEventListener}

Stops calling a function for a type of event.

## EventTarget.dispatchEvent {#EventTarget.dispatchEvent}

Calls the listeners of an event's type with it. False when a listener cancelled the event (and it can be cancelled),
otherwise true.

## AbortSignal {#AbortSignal}

Tells an operation to stop. A signal comes from an `AbortController`, or is made already aborted, aborted after a
time, or aborted when any of several signals aborts.

## AbortSignal.aborted {#AbortSignal.aborted}

Whether the signal aborted.

## AbortSignal.reason {#AbortSignal.reason}

Why the signal aborted: the reason given, else a `DOMException` named `AbortError` (`TimeoutError` for a signal
aborted after a time).

## AbortSignal.onabort {#AbortSignal.onabort}

The function called for `abort`.

## AbortSignal.throwIfAborted {#AbortSignal.throwIfAborted}

Fails with the signal's reason when it aborted.

## AbortSignal.addEventListener {#AbortSignal.addEventListener}

Calls a function when the signal aborts (the event `abort`), as for any event target.

## AbortController {#AbortController}

Makes a signal and aborts it when the program says so.

## AbortController.signal {#AbortController.signal}

The controller's signal.

## AbortController.abort {#AbortController.abort}

Aborts the signal, with a reason or an `AbortError`. A second abort does nothing.

## structuredClone {#structuredClone}

A deep copy of a value that keeps shared references and cycles: primitives and their boxed forms, dates, regular
expressions, byte buffers, typed arrays and data views, maps, sets, lists, plain objects (their own enumerable keys,
read through getters, without their prototype) and the standard error types. Anything else (functions, symbols,
promises, URLs, …) fails with a `DOMException` named `DataCloneError`.

## Headers {#Headers}

The headers of an HTTP message. Names are not case sensitive; they are listed in lower case, sorted.

## Headers.append {#Headers.append}

Adds a value to a header, keeping the values it has.

## Headers.delete {#Headers.delete}

Removes a header.

## Headers.get {#Headers.get}

All values of a header, joined with a comma and a space, or nothing.

## Headers.getSetCookie {#Headers.getSetCookie}

The values of the `Set-Cookie` headers, each on its own.

## Headers.has {#Headers.has}

Whether there is a header of a name.

## Headers.set {#Headers.set}

Sets a header to a value, replacing the values it had.

## Headers.forEach {#Headers.forEach}

Calls a function with every header's value and name.

## Headers.keys {#Headers.keys}

The names of the headers.

## Headers.values {#Headers.values}

The values of the headers.

## Headers.entries {#Headers.entries}

The headers as pairs of name and value.

## Request {#Request}

An HTTP request: a URL, a method, headers, a body, how to treat redirects and a signal that aborts it.

## Request.method {#Request.method}

The method, in upper case for the standard ones (`GET` by default).

## Request.url {#Request.url}

The URL, in full.

## Request.headers {#Request.headers}

The request's headers.

## Request.redirect {#Request.redirect}

What a redirect does: it is followed (`follow`, the default), fails the request (`error`), or is the response itself
(`manual`).

## Request.signal {#Request.signal}

The signal that aborts the request.

## Request.clone {#Request.clone}

A copy of the request, with its own body. Fails when the body was already read.

## Request.bodyUsed {#Request.bodyUsed}

Whether the body was read; a body is read once.

## Request.arrayBuffer {#Request.arrayBuffer}

The body as a byte buffer.

## Request.bytes {#Request.bytes}

The body as bytes.

## Request.json {#Request.json}

The body read as JSON.

## Request.text {#Request.text}

The body decoded as UTF-8 text.

## fetch {#fetch}

Makes an HTTP request, under the server's rules for HTTP. Gives a promise that is fulfilled with the
[response](./globals/Response.md) once it has arrived completely, whatever its status, and rejected with a `TypeError`
"fetch failed" (with the reason as its cause) when the request could not be made, also when HTTP is turned off, or
with the signal's reason when it aborted. A redirect is followed without being reported: the response's URL is the
one requested. A pending request keeps the program alive.

## MessageEvent {#MessageEvent}

The event of a message, as a [WebSocket](./globals/WebSocket.md) gets it.

## MessageEvent.data {#MessageEvent.data}

The message: text for a text frame, a byte buffer for a binary frame.

## MessageEvent.origin {#MessageEvent.origin}

Where the message came from.

## MessageEvent.lastEventId {#MessageEvent.lastEventId}

The id of the last event: empty for a WebSocket.

## MessageEvent.source {#MessageEvent.source}

The source of the message: always nothing.

## MessageEvent.ports {#MessageEvent.ports}

The message ports sent with it: always an empty list.

## CloseEvent {#CloseEvent}

The event of a closed [WebSocket](./globals/WebSocket.md): whether it closed cleanly, the code and the reason.

## CloseEvent.wasClean {#CloseEvent.wasClean}

Whether the connection closed with a closing handshake.

## CloseEvent.code {#CloseEvent.code}

The code the connection closed with (1000 is a normal close, 1006 one without a close frame).

## CloseEvent.reason {#CloseEvent.reason}

The reason the other side gave, or empty.

## AddEventListenerOptions {#AddEventListenerOptions}

<!-- seed -->
- `capture` (boolean, optional)
- `once` (boolean, optional): Remove the listener after its first call.
- `passive` (boolean, optional)
- `signal` (`AbortSignal`, optional): Remove the listener when this signal aborts.

## TextDecoderOptions {#TextDecoderOptions}

<!-- seed -->
- `fatal` (boolean, optional): Throw a `TypeError` (code `ERR_ENCODING_INVALID_ENCODED_DATA`) on invalid data instead of inserting U+FFFD.
- `ignoreBOM` (boolean, optional): Keep a leading byte order mark instead of dropping it.

## TextDecodeOptions {#TextDecodeOptions}

<!-- seed -->
- `stream` (boolean, optional): More chunks follow: an incomplete sequence at the end is kept for the next call.

## EventInit {#EventInit}

<!-- seed -->
- `bubbles` (boolean, optional)
- `cancelable` (boolean, optional)
- `composed` (boolean, optional)

## CustomEventInit {#CustomEventInit}

<!-- seed -->
- `detail` (`T`, optional)
- `bubbles` (boolean, optional)
- `cancelable` (boolean, optional)
- `composed` (boolean, optional)

## StructuredSerializeOptions {#StructuredSerializeOptions}

<!-- seed -->
- `transfer` (`ArrayBuffer[]`, optional): `ArrayBuffer`s to move instead of copy (the source buffer is detached).

## RequestInit {#RequestInit}

<!-- seed -->
- `method` (string, optional)
- `headers` (`HeadersInit`, optional)
- `body` (`BodyInit | null`, optional)
- `redirect` (`RequestRedirect`, optional): `"follow"` (default), `"manual"` (the 3xx response is returned) or `"error"` (a redirect rejects).
- `signal` (`AbortSignal | null`, optional): Abort the request: the promise rejects with the signal's reason.

## ResponseInit {#ResponseInit}

<!-- seed -->
- `status` (number, optional)
- `statusText` (string, optional)
- `headers` (`HeadersInit`, optional)

## MessageEventInit {#MessageEventInit}

<!-- seed -->
- `data` (`T`, optional)
- `origin` (string, optional)
- `lastEventId` (string, optional)
- `bubbles` (boolean, optional)
- `cancelable` (boolean, optional)
- `composed` (boolean, optional)

## CloseEventInit {#CloseEventInit}

<!-- seed -->
- `wasClean` (boolean, optional)
- `code` (number, optional)
- `reason` (string, optional)
- `bubbles` (boolean, optional)
- `cancelable` (boolean, optional)
- `composed` (boolean, optional)

## WebSocketInit {#WebSocketInit}

<!-- seed -->
Options of the second constructor argument besides a list of subprotocols (as in Node's `WebSocket`).

- `protocols` (`string | string[]`, optional)
- `headers` (`Record<string, string>`, optional): Extra headers of the handshake request.
