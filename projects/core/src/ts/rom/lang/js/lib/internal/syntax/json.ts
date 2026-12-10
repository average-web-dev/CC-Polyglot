// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/json.ts — JSON for the syntax highlighter: keys, strings, numbers, true / false /
// null, and the comments of JSON with comments (tsconfig.json). The state is 'C' inside a block comment.

import { Spans, type Language } from '/rom/lang/js/lib/internal/syntax/types';

export const json: Language = {
    name: 'json',
    aliases: ['jsonc'],
    extensions: ['json', 'jsonc'],
    line(text, state) {
        let spans = new Spans();
        let comment = state === 'C';
        let n = text.length;
        let i = 0;
        while (i < n) {
            if (comment) {
                let end = text.indexOf('*/', i);
                spans.add(i, end < 0 ? n : end + 2, 'comment');
                if (end < 0) break;
                comment = false;
                i = end + 2;
                continue;
            }
            let ch = text.charAt(i);
            if (text.startsWith('//', i)) { spans.add(i, n, 'comment'); break; }
            if (text.startsWith('/*', i)) { comment = true; continue; }
            if (ch === '"') {
                let end = i + 1;
                while (end < n && text.charAt(end) !== '"') end += text.charAt(end) === '\\' ? 2 : 1;
                end = Math.min(end + 1, n);
                // A string followed by ':' is a key.
                spans.add(i, end, /^\s*:/.test(text.slice(end)) ? 'keyword' : 'string');
                i = end;
                continue;
            }
            let word = /^(?:-?\d[\d.eE+-]*|true|false|null)/.exec(text.slice(i));
            if (word !== null && !/\w/.test(text.charAt(i - 1))) {
                spans.add(i, i + word[0].length, 'constant');
                i += word[0].length;
                continue;
            }
            i++;
        }
        return { spans: spans.list, state: comment ? 'C' : '' };
    },
};
