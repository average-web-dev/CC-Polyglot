// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/shell/expand.ts — turning words into arguments, as POSIX sh does: tilde and parameter expansion,
// field splitting of unquoted expansions, pathname expansion (globbing `*`, `?`, `[...]` of unquoted characters) and
// quote removal. A pattern that matches nothing stays as it is.

import fs from 'fs';
import type { Word } from '/rom/lang/js/lib/internal/shell/syntax';

/** What a word's `$NAME` / `$?` / … stands for. */
export type Lookup = (name: string) => string | undefined;

/** One field being built: its text, and the same text with unquoted glob characters active (others escaped). */
interface Field {
    text: string;
    pattern: string;
    glob: boolean;
    /** Something quoted was part of it (so an empty field is kept). */
    quoted: boolean;
}

const GLOB_CHARS = /[*?[]/;

function escapeGlob(text: string): string {
    return text.replace(/[*?[\]\\]/g, '\\$&');
}

/**
 * Expand `word` into fields (arguments). `cwd` is where relative patterns are matched; `home` replaces `~`. A quoted
 * `"$@"` gives one field per entry of `positional` (none if it is empty).
 */
export function expandWord(word: Word, lookup: Lookup, cwd: string, home = '/', positional?: string[]): string[] {
    let fields: Field[] = [];
    let current: Field | null = null;
    let add = (text: string, quoted: boolean) => {
        let field: Field = current ?? { text: '', pattern: '', glob: false, quoted: false };
        current = field;
        field.text += text;
        if (quoted) {
            field.pattern += escapeGlob(text);
            field.quoted = true;
        } else {
            field.pattern += text;
            if (GLOB_CHARS.test(text)) field.glob = true;
        }
    };
    let split = () => {
        if (current !== null) fields.push(current);
        current = null;
    };
    for (let part of word.parts) {
        if (part.kind === 'tilde') {
            add(home, true);
        } else if (part.kind === 'text') {
            add(part.text, part.quoted);
        } else if (part.name === '@' && part.quoted && positional !== undefined) {
            positional.forEach((value, index) => {
                if (index > 0) split();
                add(value, true);
            });
        } else {
            let value = lookup(part.name) ?? '';
            if (part.quoted) {
                add(value, true);
                continue;
            }
            // Unquoted: split at whitespace.
            let pieces = value.split(/[ \t\n]+/);
            pieces.forEach((piece, index) => {
                if (index > 0) split();
                if (piece !== '') add(piece, false);
            });
        }
    }
    split();
    let out: string[] = [];
    for (let field of fields) {
        if (field.text === '' && !field.quoted) continue;
        if (field.glob) {
            let matches = glob(field.pattern, cwd);
            if (matches.length > 0) { out.push(...matches); continue; }
        }
        out.push(field.text);
    }
    return out;
}

/** The value of an assignment (`NAME=word`): expanded, but neither split into fields nor globbed. */
export function expandAssignment(word: Word, lookup: Lookup, home = '/'): string {
    let text = '';
    for (let part of word.parts) {
        if (part.kind === 'tilde') text += home;
        else if (part.kind === 'text') text += part.text;
        else text += lookup(part.name) ?? '';
    }
    return text;
}

/** A glob segment as a regular expression (`\` escapes the next character). */
function segmentRegExp(segment: string): RegExp {
    let re = '^';
    for (let i = 0; i < segment.length; i++) {
        let c = segment[i]!;
        if (c === '\\' && i + 1 < segment.length) {
            re += segment[i + 1]!.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&');
            i++;
        } else if (c === '*') {
            re += '.*';
        } else if (c === '?') {
            re += '.';
        } else if (c === '[') {
            let close = segment.indexOf(']', i + 2);
            if (close < 0) { re += '\\['; continue; }
            let body = segment.slice(i + 1, close);
            let negate = body[0] === '!' || body[0] === '^';
            if (negate) body = body.slice(1);
            re += '[' + (negate ? '^' : '') + body.replace(/\\/g, '\\\\').replace(/]/g, '\\]') + ']';
            i = close;
        } else {
            re += c.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&');
        }
    }
    return new RegExp(re + '$');
}

function hasGlob(segment: string): boolean {
    for (let i = 0; i < segment.length; i++) {
        if (segment[i] === '\\') { i++; continue; }
        if (GLOB_CHARS.test(segment[i]!)) return true;
    }
    return false;
}

function unescape(segment: string): string {
    return segment.replace(/\\(.)/g, '$1');
}

/** The paths matching `pattern` (relative to `cwd` unless absolute), sorted; names starting with '.' only if asked. */
export function glob(pattern: string, cwd: string): string[] {
    let absolute = pattern.startsWith('/');
    let segments = pattern.split('/').filter((segment, index) => segment !== '' || index === 0);
    if (absolute) segments.shift();
    let trailingSlash = pattern.endsWith('/');
    // [shown prefix, real directory]
    let found: [string, string][] = [[absolute ? '/' : '', absolute ? '/' : cwd]];
    segments.forEach((segment, index) => {
        let last = index === segments.length - 1;
        let next: [string, string][] = [];
        for (let [shown, dir] of found) {
            let join = (name: string): [string, string] =>
                [shown + (shown === '' || shown.endsWith('/') ? '' : '/') + name, dir.replace(/\/$/, '') + '/' + name];
            if (!hasGlob(segment)) {
                let entry = join(unescape(segment));
                if (fs.existsSync(entry[1]) && (last && !trailingSlash || isDirectory(entry[1]))) next.push(entry);
                continue;
            }
            let re = segmentRegExp(segment);
            let names: string[];
            try {
                names = fs.readdirSync(dir).slice().sort();
            } catch {
                continue;
            }
            for (let name of names) {
                if (name.startsWith('.') && !segment.startsWith('.') && !segment.startsWith('\\.')) continue;
                if (!re.test(name)) continue;
                let entry = join(name);
                if ((!last || trailingSlash) && !isDirectory(entry[1])) continue;
                next.push(entry);
            }
        }
        found = next;
    });
    return found.map(([shown]) => shown + (trailingSlash ? '/' : '')).filter((shown) => shown !== '');
}

function isDirectory(path: string): boolean {
    try {
        return fs.statSync(path).isDirectory();
    } catch {
        return false;
    }
}
