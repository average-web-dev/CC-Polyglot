---
module: snbt
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# snbt

Minecraft's stringified NBT: the text a `data get` command prints and that commands such as `give` and `summon`
take. The module reads and writes it as Minecraft 1.21.1 does, so text it accepts is text the game accepts.

### Values
SNBT has more types than a program needs to tell apart. Read, every number (byte, short, int, long, float, double)
is a number, the same as in the `nbt` of the item and block details; a long beyond 2^53 loses precision. Lists and
byte / int / long arrays are lists of their values, compounds plain objects, and `true` / `false` the bytes 1 and 0.
A word that is not a number, or a number out of its type's range such as `128b`, is a string, as in Minecraft.

So reading and writing again keeps the values, not the types: `stringify(parse(text))` writes every whole number as
an int (or a long, when it does not fit one) and every other number as a double, and byte, int and long arrays as
lists. Where the game needs a certain type (a byte flag, a float), write that part by hand.

## parse {#parse}

Reads SNBT text: a compound, a list, an array, a string or a number, with nothing after it but whitespace. Text the
game rejects (a list of mixed types, a missing `:`, an unclosed string, an escape other than of the quote or the
backslash) throws an `SnbtSyntaxError`.

## stringify {#stringify}

Writes a value as SNBT the game reads back: objects as compounds (properties without a value left out), lists as
lists of one type (all their numbers as ints, longs or doubles, whatever holds them all), strings quoted, booleans as
bytes, big integers as longs, and byte, 32-bit and 64-bit integer arrays as SNBT's byte, int and long arrays. Null,
functions, cycles and lists that mix types are errors, as are NaN and the infinities.

## SnbtSyntaxError {#SnbtSyntaxError}

The error `parse` throws: a syntax error with the code `ERR_SNBT_SYNTAX` and the `position` in the text (from 0)
where it failed, also named in its message.

## SnbtSyntaxError.code {#SnbtSyntaxError.code}

`ERR_SNBT_SYNTAX`.

## SnbtSyntaxError.position {#SnbtSyntaxError.position}

Where in the text the parse failed, counted in characters from 0.

## decode {#decode}

SNBT text read as Minecraft 1.21.1 reads it, in Lua (Lua's form of `parse`, named after lua-cjson as `json` is):
compounds are tables, lists and arrays tables with `json.array_mt`, every number a number, `true` / `false` the bytes
1 / 0. Both languages use the same parser, so a text reads alike in each. Text Minecraft would reject raises a
`SyntaxError` with the code `ERR_SNBT_SYNTAX` and the `position`, a byte from 1.

## encode {#encode}

A value written as SNBT that Minecraft reads back, in Lua (Lua's form of `stringify`): tables with the keys 1 to n
(or `json.array_mt`, `json.empty_array`) as lists of one type, other tables as compounds with their keys sorted,
strings quoted, booleans as bytes, the arrays of `byteArray`, `intArray` and `longArray` as arrays. A list's numbers
are all written as ints, longs or doubles. `nil`, `json.null`, functions, cycles and lists of mixed types raise a
`TypeError`, NaN and the infinities a `RangeError` (`ERR_SNBT_ENCODE`).

## byteArray {#byteArray}

A byte array for `encode` (`[B;…]`), in Lua, where JavaScript passes an `Int8Array` or `Uint8Array`: whole numbers
from -128 to 255, 128 to 255 written as their signed byte.

## intArray {#intArray}

An int array for `encode` (`[I;…]`), in Lua, where JavaScript passes an `Int32Array`.

## longArray {#longArray}

A long array for `encode` (`[L;…]`), in Lua, where JavaScript passes a `BigInt64Array`; exact up to 2^53, as Lua's
numbers are.

## SnbtArray {#SnbtArray}

What `byteArray`, `intArray` and `longArray` make, in Lua.

- `kind` (string): `byte`, `int` or `long`.
- `values` (table): the numbers.

