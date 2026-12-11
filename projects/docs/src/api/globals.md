---
module: globals
group: Globals
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# globals

<!-- seed -->
What every program has without `require`, as in Node and the browser:

- `require`, `process`, `console`, `setTimeout` & co., `queueMicrotask`.
- Web standards: `fetch`, `Request`, `Response`, `Headers`, `WebSocket`, `URL`, `URLSearchParams`, `TextEncoder`,
  `TextDecoder`, `atob`, `btoa`, `structuredClone`, `AbortController`, `AbortSignal`, `Event`, `EventTarget`,
  `CustomEvent`, `DOMException`.

There is no `print` (use `console.log`) and no global `sleep` (use `require('system').sleep(ticks)` or
`await require('timers/promises').setTimeout(ms)`).

## MediaError {#MediaError}

The same as [the class `MediaError` of the `audio` module](./audio#MediaError).

## Audio {#Audio}

The same as [the class `Audio` of the `audio` module](./audio/Audio).

## require {#require}

<!-- seed -->
Meant for ROM library code (`/rom/lib`); programs use the public module around it.
Load a built-in API module by name, returning its typed surface.
Load a user/ROM module (e.g. `require("/startup")`).
Meant for ROM library code (`/rom/lib`); programs use the public modules.

## console {#console}

The same as [the value of the `console` module](./console).

## module {#module}

<!-- seed -->


## exports {#exports}

<!-- seed -->


## process {#process}

The same as [the value of the `process` module](./process).

## setTimeout {#setTimeout}

<!-- seed -->
Call `callback(...args)` once after `ms` milliseconds (rounded up to whole ticks, at least one). `this` is the
returned `Timeout`.

## clearTimeout {#clearTimeout}

<!-- seed -->
Cancel a timeout; also takes its numeric id. Anything else (including `undefined`) is ignored.

## setInterval {#setInterval}

<!-- seed -->
Call `callback(...args)` every `ms` milliseconds (rounded up to whole ticks, at least one) until cleared.

## clearInterval {#clearInterval}

<!-- seed -->
Cancel an interval (the same as `clearTimeout`).

## setImmediate {#setImmediate}

<!-- seed -->
Call `callback(...args)` on the next tick of the event loop, after the current events have been handled.

## clearImmediate {#clearImmediate}

<!-- seed -->


## queueMicrotask {#queueMicrotask}

<!-- seed -->
Run `callback` as a microtask: after the current code, before anything else (like a promise reaction).

## TextEncoder {#TextEncoder}

The same as [the class `TextEncoder` of the `util` module](./util#TextEncoder).

## TextDecoder {#TextDecoder}

The same as [the class `TextDecoder` of the `util` module](./util#TextDecoder).
`windows-1252`, …, which is what the Encoding Standard makes of them). Others throw a `RangeError`.

## btoa {#btoa}

<!-- seed -->
Encode a "binary string" (every code unit below 256) as base64. Throws an `InvalidCharacterError` otherwise.

## atob {#atob}

<!-- seed -->
Decode base64 into a binary string. Whitespace is ignored, padding is optional; invalid text throws an `InvalidCharacterError`.

## DOMException {#DOMException}

<!-- seed -->


## DOMException.name {#DOMException.name}

<!-- seed -->


## DOMException.message {#DOMException.message}

<!-- seed -->


## DOMException.code {#DOMException.code}

<!-- seed -->
The legacy code of the name (`AbortError` is 20), 0 for other names.

## CustomEvent {#CustomEvent}

<!-- seed -->


## CustomEvent.detail {#CustomEvent.detail}

<!-- seed -->


## EventTarget {#EventTarget}

<!-- seed -->
An object events are dispatched on. An error thrown by a listener does not stop the dispatch: it is reported as an
unhandled rejection, which ends the thread that dispatched, as an uncaught error does.

## EventTarget.addEventListener {#EventTarget.addEventListener}

<!-- seed -->


## EventTarget.removeEventListener {#EventTarget.removeEventListener}

<!-- seed -->


## EventTarget.dispatchEvent {#EventTarget.dispatchEvent}

<!-- seed -->
Call the listeners of `event.type`; `false` if a listener cancelled the (cancelable) event.

## AbortSignal {#AbortSignal}

<!-- seed -->
Tells an operation to stop. Obtain one from an `AbortController`, `AbortSignal.abort()`, `timeout()` or `any()`.

## AbortSignal.aborted {#AbortSignal.aborted}

<!-- seed -->


## AbortSignal.reason {#AbortSignal.reason}

<!-- seed -->
Why the signal aborted (a `DOMException` named `AbortError` unless a reason was given).

## AbortSignal.onabort {#AbortSignal.onabort}

<!-- seed -->


## AbortSignal.throwIfAborted {#AbortSignal.throwIfAborted}

<!-- seed -->
Throw the reason if the signal is aborted.

## AbortSignal.addEventListener {#AbortSignal.addEventListener}

<!-- seed -->


## AbortController {#AbortController}

<!-- seed -->


## AbortController.signal {#AbortController.signal}

<!-- seed -->


## AbortController.abort {#AbortController.abort}

<!-- seed -->


## structuredClone {#structuredClone}

<!-- seed -->
A deep copy of `value` that keeps shared references and cycles: primitives, boxed primitives, `Date`, `RegExp`,
`ArrayBuffer`, typed arrays, `DataView`, `Map`, `Set`, arrays, plain objects (own enumerable string keys; getters are
read, prototypes dropped) and the standard error types. Anything else (functions, symbols, promises, `URL`, …) throws a
`DOMException` named `DataCloneError`.

## Headers {#Headers}

<!-- seed -->
HTTP headers; names are case-insensitive and listed in lower case, sorted.

## Headers.append {#Headers.append}

<!-- seed -->


## Headers.delete {#Headers.delete}

<!-- seed -->


## Headers.get {#Headers.get}

<!-- seed -->
All values of the header, joined with `, `.

## Headers.getSetCookie {#Headers.getSetCookie}

<!-- seed -->


## Headers.has {#Headers.has}

<!-- seed -->


## Headers.set {#Headers.set}

<!-- seed -->


## Headers.forEach {#Headers.forEach}

<!-- seed -->


## Headers.keys {#Headers.keys}

<!-- seed -->


## Headers.values {#Headers.values}

<!-- seed -->


## Headers.entries {#Headers.entries}

<!-- seed -->


## Request {#Request}

<!-- seed -->


## Request.method {#Request.method}

<!-- seed -->


## Request.url {#Request.url}

<!-- seed -->


## Request.headers {#Request.headers}

<!-- seed -->


## Request.redirect {#Request.redirect}

<!-- seed -->


## Request.signal {#Request.signal}

<!-- seed -->


## Request.clone {#Request.clone}

<!-- seed -->


## Request.bodyUsed {#Request.bodyUsed}

<!-- seed -->


## Request.arrayBuffer {#Request.arrayBuffer}

<!-- seed -->


## Request.bytes {#Request.bytes}

<!-- seed -->


## Request.json {#Request.json}

<!-- seed -->


## Request.text {#Request.text}

<!-- seed -->
The body decoded as UTF-8.

## fetch {#fetch}

<!-- seed -->
Make an HTTP request (over the computer's `internal/http`, so the server's `http` rules apply). Resolves with the
response once it has been received completely, for any status; rejects with a `TypeError("fetch failed", { cause })`
if the request could not be made (also when HTTP is turned off), or with the signal's reason if it aborted. A
pending request keeps the program alive.

## MessageEvent {#MessageEvent}

<!-- seed -->


## MessageEvent.data {#MessageEvent.data}

<!-- seed -->
A string for text frames, an `ArrayBuffer` for binary frames.

## MessageEvent.origin {#MessageEvent.origin}

<!-- seed -->


## MessageEvent.lastEventId {#MessageEvent.lastEventId}

<!-- seed -->


## MessageEvent.source {#MessageEvent.source}

<!-- seed -->


## MessageEvent.ports {#MessageEvent.ports}

<!-- seed -->


## CloseEvent {#CloseEvent}

<!-- seed -->


## CloseEvent.wasClean {#CloseEvent.wasClean}

<!-- seed -->


## CloseEvent.code {#CloseEvent.code}

<!-- seed -->


## CloseEvent.reason {#CloseEvent.reason}

<!-- seed -->

