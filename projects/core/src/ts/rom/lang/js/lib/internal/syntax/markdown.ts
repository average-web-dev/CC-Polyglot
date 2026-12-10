// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/markdown.ts — Markdown for the syntax highlighter: headings, rules, quotes, list
// markers, fenced code blocks, inline code, emphasis, links and HTML comments. The state is the fence of an open code
// block ('```', '~~~~' …), '<!--' inside an HTML comment, '' otherwise.

import { Spans, type Language } from '/rom/lang/js/lib/internal/syntax/types';

/** Inline code, links, emphasis and HTML comments in `text` from `from` on. Returns the state (an open comment). */
function inline(text: string, from: number, spans: Spans): string {
    let n = text.length;
    let i = from;
    while (i < n) {
        let rest = text.slice(i);
        let match: RegExpExecArray | null;
        if (rest.startsWith('<!--')) {
            let end = text.indexOf('-->', i + 4);
            spans.add(i, end < 0 ? n : end + 3, 'comment');
            if (end < 0) return '<!--';
            i = end + 3;
            continue;
        }
        if ((match = /^(`+)(?!`)[\s\S]*?[^`]\1(?!`)/.exec(rest)) !== null) {
            spans.add(i, i + match[0].length, 'string');
            i += match[0].length;
            continue;
        }
        if ((match = /^!?\[[^\]]*\]\([^)]*\)/.exec(rest)) !== null || (match = /^<[a-z]+:[^>\s]+>/.exec(rest)) !== null) {
            spans.add(i, i + match[0].length, 'special');
            i += match[0].length;
            continue;
        }
        // Emphasis: **strong**, __strong__, *em*, _em_ (an underscore only at the edge of a word).
        if ((match = /^(\*\*|__)(?=\S)[\s\S]*?\S\1/.exec(rest)) !== null
            || (match = /^\*(?=[^\s*])[^*]*[^\s*]\*|^\*[^\s*]\*/.exec(rest)) !== null
            || (!/\w/.test(text.charAt(i - 1)) && (match = /^_(?=[^\s_])[^_]*[^\s_]?_(?!\w)/.exec(rest)) !== null)) {
            spans.add(i, i + match[0].length, 'type');
            i += match[0].length;
            continue;
        }
        i += text.charAt(i) === '\\' ? 2 : 1;
    }
    return '';
}

export const markdown: Language = {
    name: 'markdown',
    aliases: ['md'],
    extensions: ['md', 'markdown'],
    line(text, state) {
        let spans = new Spans();
        let n = text.length;
        if (state === '<!--') {
            let end = text.indexOf('-->');
            spans.add(0, end < 0 ? n : end + 3, 'comment');
            if (end < 0) return { spans: spans.list, state };
            return { spans: spans.list, state: inline(text, end + 3, spans) };
        }
        if (state !== '') {
            // Inside a fenced code block, until a fence of the same character, at least as long.
            let close = /^ {0,3}(`{3,}|~{3,})\s*$/.exec(text);
            if (close !== null && close[1].charAt(0) === state.charAt(0) && close[1].length >= state.length) {
                spans.add(0, n, 'special');
                return { spans: spans.list, state: '' };
            }
            spans.add(0, n, 'string');
            return { spans: spans.list, state };
        }
        let fence = /^ {0,3}(`{3,}|~{3,})/.exec(text);
        if (fence !== null) {
            spans.add(0, n, 'special');
            return { spans: spans.list, state: fence[1] };
        }
        if (/^ {0,3}#{1,6}(\s|$)/.test(text) || /^ {0,3}=+\s*$/.test(text)) {
            spans.add(0, n, 'keyword');
            return { spans: spans.list, state: '' };
        }
        if (/^ {0,3}([-*_])( *\1){2,}\s*$/.test(text)) {
            spans.add(0, n, 'comment');
            return { spans: spans.list, state: '' };
        }
        let marker = /^(\s*>)+\s*/.exec(text);
        let at = 0;
        if (marker !== null) {
            spans.add(0, marker[0].length, 'special');
            at = marker[0].length;
        }
        let item = /^\s*(?:[-*+]|\d+[.)])(?=\s|$)/.exec(text.slice(at));
        if (item !== null) {
            spans.add(at, at + item[0].length, 'special');
            at += item[0].length;
        }
        return { spans: spans.list, state: inline(text, at, spans) };
    },
};
