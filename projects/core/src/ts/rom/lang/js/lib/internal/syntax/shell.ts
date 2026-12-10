// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/shell.ts — shell scripts (bash) for the syntax highlighter: comments, quotes,
// expansions ($x, ${x}, $(, backquotes), keywords and assignments. The state is the quote a string left open at the
// end of the line (' or "), '' otherwise.

import { Spans, type Language } from '/rom/lang/js/lib/internal/syntax/types';

const KEYWORDS = new Set(['if', 'then', 'else', 'elif', 'fi', 'for', 'while', 'until', 'do', 'done', 'case', 'esac',
    'in', 'function', 'select', 'time', 'return', 'break', 'continue', 'local', 'export', 'exit']);

/** Characters that end a word. */
const WORD_END = /[\s'"$`;|&()<>\\]/;

/** The end of the expansion starting with the '$' at `i`, or i + 1 if it is a plain '$'. */
function expansionEnd(text: string, i: number): number {
    let next = text.charAt(i + 1);
    if (next === '{') {
        let end = text.indexOf('}', i);
        return end < 0 ? text.length : end + 1;
    }
    if (next === '(') return i + 2;
    if (/[A-Za-z_]/.test(next)) {
        let end = i + 2;
        while (end < text.length && /\w/.test(text.charAt(end))) end++;
        return end;
    }
    return /[0-9@*#?$!-]/.test(next) ? i + 2 : i + 1;
}

export const shell: Language = {
    name: 'sh',
    aliases: ['bash', 'shell'],
    extensions: ['sh', 'bash'],
    line(text, state) {
        let spans = new Spans();
        let quote = state;
        let n = text.length;
        let i = 0;
        let wordStart = true;
        while (i < n) {
            if (quote === "'") {
                let end = text.indexOf("'", i);
                spans.add(i, end < 0 ? n : end + 1, 'string');
                if (end < 0) break;
                quote = '';
                i = end + 1;
                wordStart = false;
                continue;
            }
            if (quote === '"') {
                let ch = text.charAt(i);
                if (ch === '"') { spans.add(i, i + 1, 'string'); quote = ''; i++; wordStart = false; continue; }
                if (ch === '$' || ch === '`') {
                    let end = ch === '$' ? expansionEnd(text, i) : text.indexOf('`', i + 1) + 1 || n;
                    spans.add(i, end, end > i + 1 ? 'special' : 'string');
                    i = end;
                    continue;
                }
                let end = ch === '\\' ? Math.min(i + 2, n) : i + 1;
                spans.add(i, end, 'string');
                i = end;
                continue;
            }
            let ch = text.charAt(i);
            if (/\s/.test(ch)) { i++; wordStart = true; continue; }
            if (ch === '#' && wordStart) { spans.add(i, n, 'comment'); break; }
            if (ch === "'" || ch === '"') { spans.add(i, i + 1, 'string'); quote = ch; i++; continue; }
            if (ch === '$') {
                let end = expansionEnd(text, i);
                if (end > i + 1) spans.add(i, end, 'special');
                i = end;
                wordStart = false;
                continue;
            }
            if (ch === '`') {
                let end = text.indexOf('`', i + 1);
                spans.add(i, end < 0 ? n : end + 1, 'special');
                i = end < 0 ? n : end + 1;
                continue;
            }
            if (ch === '\\') { i += 2; wordStart = false; continue; }
            if (/[;|&()<>]/.test(ch)) { i++; wordStart = true; continue; }
            let start = i;
            while (i < n && !WORD_END.test(text.charAt(i))) i++;
            let word = text.slice(start, i);
            if (wordStart && KEYWORDS.has(word) && (i >= n || /[\s;|&()<>]/.test(text.charAt(i)))) {
                spans.add(start, i, 'keyword');
            } else if (wordStart) {
                let assignment = /^[A-Za-z_]\w*(?==)/.exec(word);
                if (assignment !== null) spans.add(start, start + assignment[0].length, 'special');
            }
            wordStart = false;
        }
        return { spans: spans.list, state: quote };
    },
};
