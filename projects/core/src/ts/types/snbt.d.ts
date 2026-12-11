// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `snbt` — Minecraft's stringified NBT (ROM module /rom/lib/snbt): what `data get` prints and what commands such as
// `/give` and `/summon` take, read as Minecraft 1.21.1 reads it.

/** The error `parse` throws for text Minecraft would reject. */
interface SnbtSyntaxError extends SyntaxError {
    readonly code: "ERR_SNBT_SYNTAX";
    /** Where in the text (from 0). */
    readonly position: number;
}

interface SnbtModule {
    /**
     * Read SNBT text: a compound, list, array, string or number. The values are those of the details' `nbt`: every
     * number (byte, short, int, long, float, double) a number (longs beyond 2^53 lose precision), byte / int / long
     * arrays number lists, lists arrays, compounds plain objects, `true` / `false` the bytes 1 / 0. A word that is no
     * number (or a number out of its type's range) is a string, as in Minecraft. Throws an `SnbtSyntaxError`.
     */
    parse(text: string): unknown;
    /**
     * Write a value as SNBT that Minecraft reads back: objects as compounds (undefined properties left out), arrays as
     * lists of one type (numbers all as ints, longs or doubles), strings quoted, booleans as bytes, bigints as longs,
     * `Int8Array` / `Uint8Array` / `Int32Array` / `BigInt64Array` as byte / int / long arrays. Throws a `TypeError` for
     * null, functions, cycles and lists of mixed types, a `RangeError` for NaN and the infinities.
     */
    stringify(value: unknown): string;
    SnbtSyntaxError: { new (message: string, position: number): SnbtSyntaxError; readonly prototype: SnbtSyntaxError };
}

declare function require(id: "snbt"): SnbtModule;
declare module "snbt" { const snbt: SnbtModule; export = snbt; }
