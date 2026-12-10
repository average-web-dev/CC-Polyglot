// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/types.ts — what a language of the syntax highlighter is (see ./index.ts).

/** What a run of text is; each kind has one color (SYNTAX_COLORS). */
export type TokenKind = 'comment' | 'string' | 'constant' | 'keyword' | 'type' | 'regex' | 'special';

/** Columns [start, end) of a line that are of one kind. Text outside every span is plain. */
export interface Span {
    start: number;
    end: number;
    kind: TokenKind;
}

/** The spans of one line, and the state the next line starts in. */
export interface LineResult {
    spans: Span[];
    state: string;
}

/**
 * A language: it splits one line at a time into spans. What carries over from one line to the next (an open block
 * comment, a template literal, a code block) is the state, a string ('' at the start of a file), so that lines whose
 * text and start state did not change need not be looked at again.
 */
export interface Language {
    /** The name 'filetype' uses (vim's: javascript, typescript, json, sh, markdown). */
    readonly name: string;
    /** Other names for it (js, ts, bash, md). */
    readonly aliases: readonly string[];
    /** File extensions, without the dot. */
    readonly extensions: readonly string[];
    line(text: string, state: string): LineResult;
}

/** Collects the spans of a line, merging neighbours of the same kind. */
export class Spans {
    readonly list: Span[] = [];

    add(start: number, end: number, kind: TokenKind): void {
        if (end <= start) return;
        let last = this.list[this.list.length - 1];
        if (last !== undefined && last.kind === kind && last.end === start) last.end = end;
        else this.list.push({ start, end, kind });
    }
}
