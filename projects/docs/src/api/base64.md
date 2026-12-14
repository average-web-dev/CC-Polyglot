---
module: base64
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# base64

Bytes as base64 text and back, in Lua only: JavaScript has the globals `atob` / `btoa` and `Uint8Array`'s
`toBase64` / `fromBase64`. The module has the functions of the common Lua libraries (lbase64, basexx). A Lua string
is bytes, so both functions take and give strings; the work is done in Java, as for JavaScript.

### Errors
Invalid base64 is a failure a program must expect: `decode` gives `nil` and an error (`code`
`ERR_INVALID_BASE64`, a `message`) instead of raising, so `assert(base64.decode(text))` raises it whole. A wrong
argument type raises.

## encode {#encode}

Encodes a string's bytes as base64, or base64url with `url`; `padding = false` leaves out the trailing `=`.

## decode {#decode}

Decodes base64 into bytes. Whitespace is skipped and the padding is optional, unless `strict` asks for it and for zero
bits at the end; `url` reads base64url.

## Base64Options {#Base64Options}

How `encode` writes and `decode` reads.

- `url` (boolean, optional): the base64url alphabet (`-` and `_` instead of `+` and `/`).
- `padding` (boolean, optional): write the trailing `=` (default true; `encode` only).
- `strict` (boolean, optional): require the padding and zero bits at the end (`decode` only).
