// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/snbt` — the native SNBT parser (core/apis/SnbtAPI, 20.L L6g), shared by JavaScript's and Lua's `snbt`.

interface SnbtNativeAPI {
    /**
     * SNBT text read as Minecraft 1.21.1 does, the value as JSON text (an infinity as `1e999`). Throws an error with
     * the code `ERR_SNBT_SYNTAX`, the bare reason as its message, the `position` (UTF-16 index from 0) and the
     * `bytePosition` (UTF-8 offset from 0).
     */
    parse(text: string): string;
}

declare module "internal/snbt" { const snbt: SnbtNativeAPI; export = snbt; }
