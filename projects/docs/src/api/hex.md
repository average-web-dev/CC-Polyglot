---
module: hex
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# hex

Bytes as hexadecimal text and back, in Lua only: JavaScript has `Uint8Array`'s `toHex` / `fromHex`. The
functions are named as in the common Lua libraries (basexx's `to_hex` / `from_hex` as `encode` / `decode`).

## encode {#encode}

A string's bytes as lower-case hexadecimal, two digits per byte.

## decode {#decode}

Hexadecimal of either case as bytes. An odd length or a character that is not a hex digit is a failure to expect:
`nil` and an error (`ERR_INVALID_HEX`).
