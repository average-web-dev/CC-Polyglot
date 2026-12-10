// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/shell/syntax.ts — bash's command language (a POSIX sh subset): lexing and parsing.
//
//   list      := and_or ((';' | '&') and_or)* [';' | '&']
//   and_or    := pipeline (('&&' | '||') pipeline)*
//   pipeline  := command ('|' command)*
//   command   := (NAME=value)* (word | redirect)*
//   redirect  := [n]'>' word | [n]'>>' word | [n]'<' word | [n]'>&'n | '&>' word | '&>>' word
//
// Words keep what quoting did (single quotes: literal; double quotes: `$` expands, `\` escapes `$ " \` and a
// newline; outside quotes `\` escapes any character), so expansion (expand.ts) knows what may be split and globbed.
// `#` at the start of a word starts a comment. Aliases replace the first word of a simple command with their text
// (which may hold operators: `alias lg='ls | grep'`); the result's first word is expanded again, except for an alias
// whose own expansion produced it (`alias ls='ls -a'`).

/** A piece of a word. */
export type WordPart =
    | { kind: 'text'; text: string; quoted: boolean }
    /** `$NAME`, `${NAME}`, `$?`, `$1`, … (`quoted`: inside double quotes, so not split or globbed). */
    | { kind: 'var'; name: string; quoted: boolean }
    /** `~` or `~/…` at the start of a word. */
    | { kind: 'tilde' };

export interface Word {
    parts: WordPart[];
    /** The word as typed. */
    raw: string;
}

export type RedirectOp = '>' | '>>' | '<' | '>&' | '<&';

export interface Redirect {
    /** The file descriptor redirected: 0 stdin, 1 stdout, 2 stderr, -1 both stdout and stderr (`&>`). */
    fd: number;
    op: RedirectOp;
    target: Word;
}

export interface SimpleCommand {
    assignments: { name: string; value: Word }[];
    words: Word[];
    redirects: Redirect[];
    /** The command's source text. */
    text: string;
}

export interface Pipeline {
    commands: SimpleCommand[];
    text: string;
}

export interface AndOr {
    first: Pipeline;
    rest: { op: '&&' | '||'; pipeline: Pipeline }[];
    text: string;
}

export interface ListItem {
    command: AndOr;
    /** Followed by `&`. */
    background: boolean;
}

export class SyntaxError extends Error {
    constructor(message: string) {
        super(message);
        this.name = 'SyntaxError';
    }
}

/** `aliases`: the aliases whose expansion produced the token (they are not expanded again from it). */
type Token = (
    | { type: 'word'; word: Word }
    | { type: 'op'; op: '|' | '||' | '&&' | '&' | ';' }
    | { type: 'redirect'; fd: number; op: RedirectOp }
) & { start: number; end: number; aliases?: string[] };

const NAME = /^[A-Za-z_][A-Za-z0-9_]*/;
const SPECIAL_VARS = '?$!#@*0123456789';

/** Whether `c` ends an unquoted word. */
function isBreak(c: string): boolean {
    return c === ' ' || c === '\t' || c === '\n' || c === '|' || c === '&' || c === ';' || c === '<' || c === '>';
}

/**
 * Split `source` into tokens. Throws SyntaxError on an unterminated quote. `partial` lexing (for completion) does not
 * throw: an open quote just ends the last word.
 */
export function lex(source: string, partial = false): Token[] {
    let tokens: Token[] = [];
    let i = 0;
    let n = source.length;
    while (i < n) {
        let c = source[i]!;
        if (c === ' ' || c === '\t' || c === '\n') { i++; continue; }
        if (c === '#') break;
        let start = i;
        // Operators.
        let two = source.slice(i, i + 2);
        if (two === '||' || two === '&&') { tokens.push({ type: 'op', op: two, start, end: i + 2 }); i += 2; continue; }
        if (two === '&>') {
            let append = source[i + 2] === '>';
            tokens.push({ type: 'redirect', fd: -1, op: append ? '>>' : '>', start, end: i + (append ? 3 : 2) });
            i += append ? 3 : 2;
            continue;
        }
        if (c === '|' || c === '&' || c === ';') { tokens.push({ type: 'op', op: c, start, end: i + 1 }); i++; continue; }
        if (c === '>' || c === '<') {
            i = redirect(source, i, c === '>' ? 1 : 0, start, tokens);
            continue;
        }
        // A digit directly before a redirect names the file descriptor (`2>`).
        if (c >= '0' && c <= '9') {
            let j = i;
            while (j < n && source[j]! >= '0' && source[j]! <= '9') j++;
            if (source[j] === '>' || source[j] === '<') {
                i = redirect(source, j, Number(source.slice(i, j)), start, tokens);
                continue;
            }
        }
        let word = lexWord(source, i, partial);
        tokens.push({ type: 'word', word: word.word, start, end: word.end });
        i = word.end;
    }
    return tokens;
}

function redirect(source: string, i: number, fd: number, start: number, tokens: Token[]): number {
    let c = source[i]!;
    let op: RedirectOp;
    if (c === '>' && source[i + 1] === '>') { op = '>>'; i += 2; }
    else if (source[i + 1] === '&') { op = c === '>' ? '>&' : '<&'; i += 2; }
    else { op = c as RedirectOp; i += 1; if (c === '>' && source[i] === '|') i++; }
    tokens.push({ type: 'redirect', fd, op, start, end: i });
    return i;
}

function lexWord(source: string, i: number, partial: boolean): { word: Word; end: number } {
    let parts: WordPart[] = [];
    let start = i;
    let n = source.length;
    let text = (value: string, quoted: boolean) => {
        let last = parts[parts.length - 1];
        if (last !== undefined && last.kind === 'text' && last.quoted === quoted) last.text += value;
        else parts.push({ kind: 'text', text: value, quoted });
    };
    if (source[i] === '~' && (i + 1 >= n || source[i + 1] === '/' || isBreak(source[i + 1]!))) {
        parts.push({ kind: 'tilde' });
        i++;
    }
    while (i < n) {
        let c = source[i]!;
        if (isBreak(c)) break;
        if (c === '\\') {
            if (i + 1 < n) {
                if (source[i + 1] !== '\n') text(source[i + 1]!, true);
                i += 2;
            } else {
                i++;
            }
            continue;
        }
        if (c === "'") {
            let close = source.indexOf("'", i + 1);
            if (close < 0) {
                if (!partial) throw new SyntaxError("unexpected end of line while looking for matching `''");
                close = n;
            }
            text(source.slice(i + 1, close), true);
            // An empty quoted string is still a word ('').
            if (close === i + 1) text('', true);
            i = Math.min(close + 1, n);
            continue;
        }
        if (c === '"') {
            i++;
            let closed = false;
            if (source[i] === '"') text('', true);
            while (i < n) {
                let d = source[i]!;
                if (d === '"') { closed = true; i++; break; }
                if (d === '\\' && i + 1 < n && '$"\\`\n'.includes(source[i + 1]!)) {
                    if (source[i + 1] !== '\n') text(source[i + 1]!, true);
                    i += 2;
                    continue;
                }
                if (d === '$') {
                    let variable = lexVar(source, i, true);
                    if (variable !== undefined) { parts.push(variable.part); i = variable.end; continue; }
                }
                text(d, true);
                i++;
            }
            if (!closed && !partial) throw new SyntaxError('unexpected end of line while looking for matching `"\'');
            continue;
        }
        if (c === '$') {
            let variable = lexVar(source, i, false);
            if (variable !== undefined) { parts.push(variable.part); i = variable.end; continue; }
        }
        text(c, false);
        i++;
    }
    return { word: { parts, raw: source.slice(start, i) }, end: i };
}

function lexVar(source: string, i: number, quoted: boolean): { part: WordPart; end: number } | undefined {
    let next = source[i + 1];
    if (next === undefined) return undefined;
    if (next === '{') {
        let close = source.indexOf('}', i + 2);
        if (close < 0) return undefined;
        let name = source.slice(i + 2, close);
        if (!NAME.test(name) && !(name.length === 1 && SPECIAL_VARS.includes(name)) && !/^\d+$/.test(name)) {
            throw new SyntaxError(`\${${name}}: bad substitution`);
        }
        return { part: { kind: 'var', name, quoted }, end: close + 1 };
    }
    if (SPECIAL_VARS.includes(next)) return { part: { kind: 'var', name: next, quoted }, end: i + 2 };
    let match = NAME.exec(source.slice(i + 1));
    if (match === null) return undefined;
    return { part: { kind: 'var', name: match[0], quoted }, end: i + 1 + match[0].length };
}

/** A word's text when it is plain (no quotes, no expansion): what aliases and assignments look at. */
export function plainText(word: Word): string | undefined {
    if (word.parts.length !== 1) return word.parts.length === 0 ? '' : undefined;
    let part = word.parts[0]!;
    return part.kind === 'text' && !part.quoted ? part.text : undefined;
}

const ASSIGNMENT = /^([A-Za-z_][A-Za-z0-9_]*)=/;

/** `NAME=value` as a word: the name and the value's parts, or undefined. */
function assignmentOf(word: Word): { name: string; value: Word } | undefined {
    let first = word.parts[0];
    if (first === undefined || first.kind !== 'text' || first.quoted) return undefined;
    let match = ASSIGNMENT.exec(first.text);
    if (match === null) return undefined;
    let rest: WordPart[] = [];
    let remainder = first.text.slice(match[0].length);
    // `NAME=~/dir`: the tilde expands as at the start of a word.
    if (remainder[0] === '~' && (remainder.length === 1 && word.parts.length === 1 || remainder[1] === '/')) {
        rest.push({ kind: 'tilde' });
        remainder = remainder.slice(1);
    }
    if (remainder !== '') rest.push({ kind: 'text', text: remainder, quoted: false });
    rest.push(...word.parts.slice(1));
    return { name: match[1]!, value: { parts: rest, raw: word.raw.slice(match[0].length) } };
}

/**
 * Parse a command line into a list. `aliases` (name → replacement text) apply to the first word of each simple
 * command.
 */
export function parse(source: string, aliases: Record<string, string> = {}): ListItem[] {
    let tokens = lex(source);
    let pos = 0;
    let peek = () => tokens[pos];
    let unexpected = (token: Token | undefined): never => {
        let text = token === undefined ? 'newline' : source.slice(token.start, token.end);
        throw new SyntaxError(`syntax error near unexpected token \`${text}'`);
    };

    let simple = (): SimpleCommand => {
        let command: SimpleCommand = { assignments: [], words: [], redirects: [], text: '' };
        let start = peek()?.start ?? source.length;
        let end = start;
        while (true) {
            let token = peek();
            if (token === undefined || token.type === 'op') break;
            pos++;
            end = token.end;
            if (token.type === 'redirect') {
                let target = peek();
                if (token.op === '>&' || token.op === '<&') {
                    if (target === undefined || target.type !== 'word' || !/^\d$/.test(plainText(target.word) ?? '')) {
                        // `>&file` is `&>file`.
                        if (target !== undefined && target.type === 'word' && token.op === '>&') {
                            pos++;
                            end = target.end;
                            command.redirects.push({ fd: token.fd === 1 ? -1 : token.fd, op: '>', target: target.word });
                            continue;
                        }
                        unexpected(target);
                    }
                } else if (target === undefined || target.type !== 'word') {
                    unexpected(target);
                }
                pos++;
                end = (target as Token).end;
                command.redirects.push({ fd: token.fd, op: token.op, target: (target as Extract<Token, { type: 'word' }>).word });
                continue;
            }
            if (command.words.length === 0) {
                let assignment = assignmentOf(token.word);
                if (assignment !== undefined) {
                    command.assignments.push(assignment);
                    continue;
                }
                let name = plainText(token.word);
                let from = token.aliases ?? [];
                if (name !== undefined && Object.prototype.hasOwnProperty.call(aliases, name) && from.indexOf(name) < 0) {
                    let replacement = lex(aliases[name]!);
                    let origin = [...from, name];
                    tokens.splice(pos, 0, ...replacement.map((t) => ({ ...t, start: token.start, end: token.end, aliases: origin })));
                    continue;
                }
            }
            command.words.push(token.word);
        }
        command.text = source.slice(start, end).trim();
        return command;
    };

    let pipeline = (): Pipeline => {
        let start = peek()?.start ?? source.length;
        let commands = [simple()];
        while (peek()?.type === 'op' && (peek() as { op: string }).op === '|') {
            pos++;
            commands.push(simple());
        }
        for (let command of commands) {
            if (command.words.length === 0 && command.assignments.length === 0 && command.redirects.length === 0) {
                unexpected(tokens[pos]);
            }
        }
        let end = pos > 0 ? tokens[pos - 1]!.end : start;
        return { commands, text: source.slice(start, end).trim() };
    };

    let andOr = (): AndOr => {
        let start = peek()?.start ?? source.length;
        let first = pipeline();
        let rest: AndOr['rest'] = [];
        while (true) {
            let token = peek();
            if (token === undefined || token.type !== 'op' || (token.op !== '&&' && token.op !== '||')) break;
            pos++;
            rest.push({ op: token.op, pipeline: pipeline() });
        }
        let end = pos > 0 ? tokens[pos - 1]!.end : start;
        return { first, rest, text: source.slice(start, end).trim() };
    };

    let items: ListItem[] = [];
    while (pos < tokens.length) {
        let token = peek()!;
        if (token.type === 'op' && (token.op === ';' || token.op === '&' || token.op === '|' || token.op === '&&' || token.op === '||')) {
            unexpected(token);
        }
        let command = andOr();
        let separator = peek();
        let background = false;
        if (separator !== undefined) {
            if (separator.type !== 'op' || (separator.op !== ';' && separator.op !== '&')) unexpected(separator);
            background = (separator as { op: string }).op === '&';
            pos++;
        }
        items.push({ command, background });
    }
    return items;
}

/**
 * The command lines of a script: its lines, where a line ending in an unquoted `\` continues on the next one and a
 * quote left open continues it with the newline kept.
 */
export function commandLines(text: string): string[] {
    let out: string[] = [];
    let pending = '';
    let open = false;
    for (let line of text.split('\n')) {
        let joined = open ? pending + '\n' + line : pending + line;
        open = false;
        let trailing = /\\+$/.exec(joined);
        if (trailing !== null && trailing[0].length % 2 === 1 && !isOpen(joined.slice(0, -1))) {
            pending = joined.slice(0, -1);
            continue;
        }
        if (isOpen(joined)) {
            pending = joined;
            open = true;
            continue;
        }
        out.push(joined);
        pending = '';
    }
    if (pending !== '') out.push(pending);
    return out;
}

/** Whether `source` ends inside a quote. */
function isOpen(source: string): boolean {
    try {
        lex(source);
        return false;
    } catch (error: unknown) {
        return error instanceof SyntaxError && error.message.startsWith('unexpected end of line while looking for matching');
    }
}

/** The words of the last simple command of `line` as far as it is typed (completion), and how the last one starts. */
export interface CompletionPoint {
    /** The earlier words of the command being typed, as typed. */
    words: string[];
    /** The word under the cursor, unquoted, and as typed. */
    partial: string;
    raw: string;
    /** The partial word is the target of a redirect. */
    redirect: boolean;
}

/** Where completion is in `line` (the text up to the cursor). */
export function completionPoint(line: string): CompletionPoint {
    let tokens: Token[];
    try {
        tokens = lex(line, true);
    } catch {
        tokens = [];
    }
    let endsInSpace = line.length === 0 || /[\s|&;<>]$/.test(line) && !/\\\s$/.test(line);
    let last = tokens[tokens.length - 1];
    let partialToken = !endsInSpace && last !== undefined && last.type === 'word' && last.end === line.length ? last : undefined;
    let before = partialToken !== undefined ? tokens.slice(0, -1) : tokens;
    let start = 0;
    for (let i = before.length - 1; i >= 0; i--) {
        if (before[i]!.type === 'op') { start = i + 1; break; }
    }
    let command = before.slice(start);
    let redirect = command.length > 0 && command[command.length - 1]!.type === 'redirect';
    let words: string[] = [];
    for (let i = 0; i < command.length; i++) {
        let token = command[i]!;
        if (token.type === 'redirect') { i++; continue; }
        if (token.type === 'word') {
            if (words.length === 0 && assignmentOf(token.word) !== undefined) continue;
            words.push(unquote(token.word));
        }
    }
    return {
        words,
        partial: partialToken !== undefined ? unquote(partialToken.word) : '',
        raw: partialToken !== undefined ? line.slice(partialToken.start) : '',
        redirect,
    };
}

/** A word's text without its quotes (variables as typed). */
export function unquote(word: Word): string {
    return word.parts.map((part) => part.kind === 'text' ? part.text : part.kind === 'tilde' ? '~' : `$${part.name}`).join('');
}

/** `text` quoted for the shell, when it needs to be (completion inserts names with spaces like this). */
export function quote(text: string): string {
    if (text === '') return "''";
    // A leading `~` would expand, and so would a leading `NAME=` start an assignment.
    let lead = text[0] === '~' || /^[A-Za-z_][A-Za-z0-9_]*=/.test(text) ? '\\' : '';
    if (/^[A-Za-z0-9_@%+=:,./~-]+$/.test(text)) return lead + text;
    return lead + text.replace(/([\s'"\\$`|&;<>()*?[\]#!{}])/g, '\\$1');
}
