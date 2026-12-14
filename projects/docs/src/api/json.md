---
module: json
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# json

JSON text to values and back, in Lua only: JavaScript has its built-in `JSON` (`JSON.parse`, `JSON.stringify`). The
module has the functions and names of lua-cjson. Reading is strict, as in RFC 8259 (no comments, no trailing comma,
valid UTF-8 only); writing gives what `JSON.stringify` gives, with the keys of every object sorted, since Lua tables
keep no order.

### Tables and JSON
- An object becomes a table keyed by its member names (strings, also for `"1"`); a later member of the same name
  replaces an earlier one.
- An array becomes a table keyed 1..n with `json.array_mt` as its metatable, so that an empty array is written back
  as `[]`.
- null becomes `json.null`, never nil: an array keeps its length and an object its keys.
- A table keyed exactly 1..n is written as an array, an empty table as `{}`; `json.empty_array` and a table with
  `json.array_mt` as `[]`. A table keyed by other positive integers (a list with holes) is refused: write
  `json.null` for a missing item. Number keys of an object are written as strings.
- Numbers are written as JavaScript writes them (`1`, `0.5`, `1e+21`); NaN and the infinities are refused.

### Errors
`decode` raises a `SyntaxError` with the code `ERR_JSON_PARSE` and the fields `position` (the byte where the text
stopped being JSON, from 1), `line` and `column`. `encode` raises a `TypeError`: `ERR_JSON_CYCLE` for a table that
contains itself, `ERR_JSON_ENCODE` for a value without a JSON form (a function, a list with holes, NaN, text that is
not UTF-8, tables nested more than 128 deep).

## decode {#decode}

Reads JSON text into Lua values.

## encode {#encode}

Writes a value as JSON text. The options are a table; nil writes the text without spaces.

## null {#null}

The value of JSON's null, in both directions.

## empty_array {#empty_array}

An empty array: `encode` writes it as `[]`.

## array_mt {#array_mt}

The metatable that marks a table as an array, also when it is empty. Every array `decode` returns has it, and the
native functions take such a table as a list.

## JsonEncodeOptions {#JsonEncodeOptions}

How `encode` writes.

- `indent` (number or text, optional): the number of spaces to indent by (at most 10), or the text to indent with
  (its first 10 characters), as the `space` of `JSON.stringify`; each member and item then goes on a line of its own.
