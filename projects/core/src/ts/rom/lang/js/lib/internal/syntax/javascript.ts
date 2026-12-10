// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/syntax/javascript.ts — JavaScript and TypeScript for the syntax highlighter.
//
// The state carried to the next line is a stack: 'T' inside a template literal's text, 'E' inside one of its `${…}`
// expressions, '{' a brace opened in such an expression, 'C' (on top) inside a block comment, a quote (on top) inside
// a string continued with a backslash at the end of the line. A leading 'x' says that a '/' at the start of the next
// line divides (the line ended with a value) instead of starting a regular expression.

import { Spans, type Language, type LineResult, type TokenKind } from '/rom/lang/js/lib/internal/syntax/types';

const KEYWORDS = new Set([
    'as', 'async', 'await', 'break', 'case', 'catch', 'class', 'const', 'continue', 'debugger', 'default', 'delete',
    'do', 'else', 'export', 'extends', 'finally', 'for', 'from', 'function', 'if', 'import', 'in', 'instanceof', 'let',
    'new', 'of', 'return', 'static', 'super', 'switch', 'this', 'throw', 'try', 'typeof', 'var', 'void', 'while',
    'with', 'yield',
]);

const TS_KEYWORDS = new Set([
    'abstract', 'asserts', 'declare', 'enum', 'implements', 'infer', 'interface', 'is', 'keyof', 'module', 'namespace',
    'override', 'private', 'protected', 'public', 'readonly', 'satisfies', 'type', 'unique',
]);

const TS_TYPES = new Set(['any', 'bigint', 'boolean', 'never', 'number', 'object', 'string', 'symbol', 'unknown']);

const CONSTANTS = new Set(['true', 'false', 'null', 'undefined', 'NaN', 'Infinity']);

/** Keywords after which a '/' starts a regular expression. */
const BEFORE_EXPRESSION = new Set(['return', 'typeof', 'instanceof', 'in', 'of', 'new', 'delete', 'void', 'throw',
    'case', 'do', 'else', 'yield', 'await']);

const NAME_START = /[A-Za-z_$\u0080-￿]/;
const NAME_PART = /[\w$\u0080-￿]/;

/** What a name is: a keyword, a constant, a type (capitalised, or a TypeScript primitive) or plain (undefined). */
function nameKind(name: string, ts: boolean): TokenKind | undefined {
    if (CONSTANTS.has(name)) return 'constant';
    if (KEYWORDS.has(name) || (ts && TS_KEYWORDS.has(name))) return 'keyword';
    if (ts && TS_TYPES.has(name)) return 'type';
    if (/^[A-Z][A-Z0-9_]+$/.test(name)) return 'constant';
    if (/^[A-Z]/.test(name)) return 'type';
    return undefined;
}

function scan(text: string, state: string, ts: boolean): LineResult {
    let spans = new Spans();
    let regexAllowed = !state.startsWith('x');
    let stack = (regexAllowed ? state : state.slice(1)).split('');
    let top = () => stack[stack.length - 1];
    let i = 0;
    let n = text.length;
    let afterDot = false;
    /** The end of a quoted string or template text from `i` (an escaped character is skipped). */
    let until = (from: number, stop: (at: number) => boolean): number => {
        let at = from;
        while (at < n && !stop(at)) at += text.charAt(at) === '\\' ? 2 : 1;
        return Math.min(at, n);
    };
    /** Whether the line ends with a backslash that is not itself escaped (a string goes on in the next line). */
    let continued = (): boolean => /(^|[^\\])(\\\\)*\\$/.test(text);

    while (i < n) {
        let mode = top();
        if (mode === 'C') {
            let end = text.indexOf('*/', i);
            if (end < 0) { spans.add(i, n, 'comment'); i = n; break; }
            spans.add(i, end + 2, 'comment');
            stack.pop();
            i = end + 2;
            continue;
        }
        if (mode === '"' || mode === "'") {
            let end = until(i, (at) => text.charAt(at) === mode);
            spans.add(i, Math.min(end + 1, n), 'string');
            if (end < n || !continued()) stack.pop();
            i = end + 1;
            regexAllowed = false;
            continue;
        }
        if (mode === 'T') {
            let end = until(i, (at) => text.charAt(at) === '`' || text.startsWith('${', at));
            spans.add(i, end, 'string');
            if (end >= n) { i = n; break; }
            if (text.charAt(end) === '`') {
                spans.add(end, end + 1, 'string');
                stack.pop();
                i = end + 1;
                regexAllowed = false;
            } else {
                spans.add(end, end + 2, 'special');
                stack.push('E');
                i = end + 2;
                regexAllowed = true;
            }
            continue;
        }

        let ch = text.charAt(i);
        if (/\s/.test(ch)) { i++; continue; }
        if (text.startsWith('//', i)) { spans.add(i, n, 'comment'); i = n; break; }
        if (text.startsWith('/*', i)) {
            stack.push('C');
            spans.add(i, i + 2, 'comment');
            i += 2;
            continue;
        }
        if (ch === '"' || ch === "'") {
            let end = until(i + 1, (at) => text.charAt(at) === ch);
            spans.add(i, Math.min(end + 1, n), 'string');
            if (end >= n && continued()) stack.push(ch);
            i = end + 1;
            regexAllowed = false;
            continue;
        }
        if (ch === '`') {
            spans.add(i, i + 1, 'string');
            stack.push('T');
            i++;
            continue;
        }
        if (NAME_START.test(ch) || ch === '#') {
            let start = i++;
            while (i < n && NAME_PART.test(text.charAt(i))) i++;
            let name = text.slice(start, i);
            // A property (after '.') is never a keyword: x.default, x.type.
            let kind = afterDot || ch === '#' ? undefined : nameKind(name, ts);
            afterDot = false;
            if (kind !== undefined) spans.add(start, i, kind);
            regexAllowed = kind === 'keyword' && BEFORE_EXPRESSION.has(name);
            continue;
        }
        if (/\d/.test(ch) || (ch === '.' && /\d/.test(text.charAt(i + 1)))) {
            let start = i++;
            while (i < n && /[\w.]/.test(text.charAt(i))) {
                // An exponent's sign belongs to the number: 1e-5.
                if (/[eE]/.test(text.charAt(i)) && /[+-]/.test(text.charAt(i + 1)) && !/^0[xX]/.test(text.slice(start))) i++;
                i++;
            }
            spans.add(start, i, 'constant');
            regexAllowed = false;
            continue;
        }
        if (ch === '/' && regexAllowed) {
            let start = i++;
            let inClass = false;
            while (i < n) {
                let c = text.charAt(i);
                if (c === '\\') { i += 2; continue; }
                if (c === '[') inClass = true;
                else if (c === ']') inClass = false;
                else if (c === '/' && !inClass) break;
                i++;
            }
            i = Math.min(i + 1, n);
            while (i < n && /[a-z]/.test(text.charAt(i))) i++;
            spans.add(start, i, 'regex');
            regexAllowed = false;
            continue;
        }
        if (ch === '{' && (mode === 'E' || mode === '{')) stack.push('{');
        if (ch === '}' && mode === '{') stack.pop();
        else if (ch === '}' && mode === 'E') {
            stack.pop();
            spans.add(i, i + 1, 'special');
            i++;
            regexAllowed = false;
            continue;
        }
        regexAllowed = ch !== ')' && ch !== ']' && ch !== '}';
        afterDot = ch === '.' && text.charAt(i + 1) !== '.' && text.charAt(i - 1) !== '.';
        i++;
    }
    return { spans: spans.list, state: (regexAllowed ? '' : 'x') + stack.join('') };
}

export const javascript: Language = {
    name: 'javascript',
    aliases: ['js'],
    extensions: ['js', 'mjs', 'cjs', 'jsx'],
    line: (text, state) => scan(text, state, false),
};

export const typescript: Language = {
    name: 'typescript',
    aliases: ['ts'],
    extensions: ['ts', 'mts', 'cts', 'tsx'],
    line: (text, state) => scan(text, state, true),
};
