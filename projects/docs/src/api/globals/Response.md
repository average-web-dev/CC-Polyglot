---
module: globals
class: Response
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Response

An HTTP response: its status, headers and body, as [`fetch`](../globals.md#fetch) gives it or a program makes it.
The body is read once, as bytes, text or JSON.

## Response {#Response}

Makes a response from a body (text, bytes, URL parameters or nothing), a status (200 by default), a status text and
headers. A response can also be made as an error, as JSON or as a redirect to a URL.

## type {#Response.type}

The kind of response: `basic` for one from `fetch`, `default` for one a program made, `error` for an error response.

## url {#Response.url}

The URL requested (the target of a redirect is not reported); empty for a response a program made.

## redirected {#Response.redirected}

Whether redirects were followed: always false, as they are followed without being reported.

## status {#Response.status}

The status code (200, 404, …).

## ok {#Response.ok}

Whether the status is a success, from 200 to 299.

## statusText {#Response.statusText}

The status text the server sent (`OK`).

## headers {#Response.headers}

The [headers](../globals.md#Headers) of the response; those of a response from `fetch` cannot be changed.

## clone {#Response.clone}

A copy of the response, with its own body. Fails when the body was already read.

## bodyUsed {#Response.bodyUsed}

Whether the body was read; a body is read once.

## arrayBuffer {#Response.arrayBuffer}

The body as a byte buffer.

## bytes {#Response.bytes}

The body as bytes.

## json {#Response.json}

The body read as JSON.

## text {#Response.text}

The body decoded as UTF-8 text.
