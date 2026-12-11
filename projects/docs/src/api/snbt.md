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
