// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/term_output.ts — the stream each Term writes to, so ROM code can batch a Term's writes (cork /
// uncork, #57) without a public Term API for it.

const outputs = new WeakMap<object, TtyWriteStream>();

/** Called by the Term constructor. */
export function registerOutput(term: object, output: TtyWriteStream): void {
    outputs.set(term, output);
}

/**
 * Run `draw` with the output of `term` corked, so what it writes reaches the terminal as one write. Anything that is
 * not a Term (an object that only looks like one) is drawn as it is.
 */
export function batched<T>(term: object, draw: () => T): T {
    let output = outputs.get(term);
    if (output === undefined || typeof output.cork !== 'function') return draw();
    output.cork();
    try {
        return draw();
    } finally {
        output.uncork();
    }
}

/** Write control sequences to the output of `term` as they are; false when `term` is no Term (nothing written). */
export function writeRaw(term: object, data: string): boolean {
    let output = outputs.get(term);
    if (output === undefined) return false;
    output.write(data);
    return true;
}
