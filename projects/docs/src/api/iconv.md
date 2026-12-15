---
module: iconv
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# iconv

Converts text between encodings, in Lua only, after lua-iconv: `iconv.new(to, from)` gives a converter, and
`cd:iconv(chunk)` converts. A Lua string is bytes and Lua's text is UTF-8, so JavaScript's `TextEncoder` has nothing
left to do in Lua; what `TextDecoder` does beyond that is here: UTF-8 from and to ISO-8859-1 (`latin1`) and
windows-1252 (`cp1252`), and checking or repairing UTF-8 that arrives in chunks (a sequence cut at the end of one
chunk is completed by the next). The decoders are Java's, the same as JavaScript's.

### Errors
An unsupported pair of encodings and, for a `fatal` converter, invalid UTF-8 are failures to expect: `nil` and an
error (`ERR_ENCODING_NOT_SUPPORTED`, `ERR_ENCODING_INVALID_ENCODED_DATA`). Without `fatal`, invalid UTF-8 becomes
U+FFFD, and a character ISO-8859-1 or windows-1252 lacks becomes `?`.

## new {#new}

A converter from one encoding to another, one of them (or both) UTF-8. The names are case-insensitive: `utf-8` /
`utf8`, `iso-8859-1` / `latin1`, `windows-1252` / `cp1252`.

## convert {#convert}

Converts a whole string at once: a converter's `iconv` and `finish`.

## IconvConverter {#IconvConverter}

The converter of one stream.

## IconvConverter.to {#IconvConverter.to}

The encoding it converts to: `"utf-8"`, `"latin1"` or `"windows-1252"`, whatever alias `new` was given.

## IconvConverter.from {#IconvConverter.from}

The encoding it converts from, named as `to` is.

## IconvConverter.fatal {#IconvConverter.fatal}

Whether invalid UTF-8 gives an error instead of U+FFFD.

## IconvConverter.iconv {#IconvConverter.iconv}

Converts the next chunk of the stream.

## IconvConverter.finish {#IconvConverter.finish}

Ends the stream: an incomplete UTF-8 sequence at its end becomes U+FFFD (or an error, if fatal). The converter starts a
new stream afterwards.

## IconvOptions {#IconvOptions}

How a converter treats its input.

- `fatal` (boolean, optional): invalid UTF-8 gives `nil` and an error instead of U+FFFD.
- `bom` (text, optional): `"keep"` keeps a leading UTF-8 byte order mark; by default it is dropped.
