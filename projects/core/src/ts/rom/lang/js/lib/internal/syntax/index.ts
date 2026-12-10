// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/index.ts — the syntax highlighter of vi and edit (#10).
//
// A language (./javascript.ts, ./json.ts, ./shell.ts, ./markdown.ts) splits a line into spans of a kind (comment,
// string, keyword …), starting in the state the line before left (an open block comment, a template literal, a code
// block). A Highlighter keeps each line's spans and end state, and works a line out again only when its text or its
// start state changed, so typing in a long file looks at the changed lines and those below them that it affects.

import { ColorIndex } from '/rom/lang/js/lib/term';
import { javascript, typescript } from '/rom/lang/js/lib/internal/syntax/javascript';
import { json } from '/rom/lang/js/lib/internal/syntax/json';
import { markdown } from '/rom/lang/js/lib/internal/syntax/markdown';
import { shell } from '/rom/lang/js/lib/internal/syntax/shell';
import type { Language, Span, TokenKind } from '/rom/lang/js/lib/internal/syntax/types';

export type { Language, Span, TokenKind } from '/rom/lang/js/lib/internal/syntax/types';

export const LANGUAGES: readonly Language[] = [javascript, typescript, json, shell, markdown];

/** The color of each kind of text (plain text stays white). */
export const SYNTAX_COLORS: Readonly<Record<TokenKind, ColorIndex>> = Object.freeze({
    comment: ColorIndex.GRAY,
    string: ColorIndex.RED,
    constant: ColorIndex.MAGENTA,
    keyword: ColorIndex.YELLOW,
    type: ColorIndex.GREEN,
    regex: ColorIndex.ORANGE,
    special: ColorIndex.CYAN,
});

/** The language called `name` (its name or an alias, any case), or undefined. */
export function languageNamed(name: string): Language | undefined {
    let key = name.toLowerCase();
    return LANGUAGES.find((language) => language.name === key || language.aliases.indexOf(key) >= 0);
}

/** The language of a file, from its extension, else from the program its first line (`#!`) names; or undefined. */
export function detectLanguage(path: string | undefined, firstLine = ''): Language | undefined {
    let name = path?.slice(path.lastIndexOf('/') + 1) ?? '';
    let dot = name.lastIndexOf('.');
    if (dot > 0) {
        let extension = name.slice(dot + 1).toLowerCase();
        let found = LANGUAGES.find((language) => language.extensions.indexOf(extension) >= 0);
        if (found !== undefined) return found;
    }
    let shebang = /^#!\s*(\S+)(?:\s+(\S+))?/.exec(firstLine);
    if (shebang === null) return undefined;
    // #!/usr/bin/env node: the program is the argument.
    let program = shebang[1].endsWith('/env') && shebang[2] !== undefined ? shebang[2] : shebang[1];
    program = program.slice(program.lastIndexOf('/') + 1);
    if (program === 'sh' || program === 'bash') return shell;
    if (program === 'node' || program === 'js') return javascript;
    return undefined;
}

interface Entry {
    text: string;
    start: string;
    spans: Span[];
    end: string;
}

/** Spans of the lines of one text in one language, worked out as they are needed and kept until they change. */
export class Highlighter {
    readonly language: Language;
    #cache: (Entry | undefined)[] = [];

    constructor(language: Language) {
        this.language = language;
    }

    /**
     * The spans of lines `first` to `last` (both included), one array per line; `line(i)` is the text of line i. Every
     * line before them is looked at too (its end state is where the next one starts), but worked out again only if
     * it changed.
     */
    spans(first: number, last: number, line: (i: number) => string): Span[][] {
        let out: Span[][] = [];
        let state = '';
        for (let i = 0; i <= last; i++) {
            let text = line(i);
            let entry = this.#cache[i];
            if (entry === undefined || entry.text !== text || entry.start !== state) {
                let result = this.language.line(text, state);
                entry = { text, start: state, spans: result.spans, end: result.state };
                this.#cache[i] = entry;
            }
            if (i >= first) out.push(entry.spans);
            state = entry.end;
        }
        return out;
    }

    /**
     * Lines `line + 1` to `line + removed` were replaced by `inserted` new ones (`line` itself changed too): what is
     * known about the lines after them moves along, so they need not be worked out again.
     */
    edited(line: number, removed: number, inserted: number): void {
        if (removed === inserted) return;
        if (line + 1 >= this.#cache.length) return;
        this.#cache.splice(line + 1, removed, ...new Array<Entry | undefined>(inserted));
    }
}

/** The kind of each column of a line of `length` characters (undefined: plain). */
export function kindsOf(spans: readonly Span[], length: number): (TokenKind | undefined)[] {
    let kinds = new Array<TokenKind | undefined>(length).fill(undefined);
    for (let span of spans) {
        for (let col = span.start; col < Math.min(span.end, length); col++) kinds[col] = span.kind;
    }
    return kinds;
}
