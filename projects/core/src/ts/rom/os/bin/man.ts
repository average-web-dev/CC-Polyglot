// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/os/bin/man.ts — manual pages.
//
//   man <name>          a program's page (section 1: its `command` metadata — usage, arguments, options, examples —
//                       then /rom/man/<name>.md), else a module's (section 3: /rom/man/lib/<name>.md)
//   man -s 3 <name>     only that section (`man -s 3 config`: the module, not the program)
//   man -k <word>       the programs and modules whose name or summary contains the word
//
// Pages are Markdown, shown paged on a terminal (internal/pager) and as plain text in a pipe.

import fs from 'fs';
import { defineCommand } from 'util';
import { ColorIndex } from '/rom/lib/term';
import { page, wrapSpans, type Line, type Span } from '/rom/lib/internal/pager';
import { commandOf, manifestEntries } from '/rom/lib/internal/shell/metadata';
import { builtins } from '/rom/lib/internal/shell/builtins';
import { programNames } from '/rom/lib/internal/path';

/** Where the pages are: section 1 (programs, topics) and 3 (modules). */
const DIRS: Record<string, string> = { 1: '/rom/man', 3: '/rom/man/lib' };

function pagesIn(section: string): string[] {
    let dir = DIRS[section]!;
    try {
        return (fs.readdirSync(dir) as string[]).filter((name) => name.endsWith('.md')).map((name) => name.slice(0, -3));
    } catch {
        return [];
    }
}

/** Every name man knows: programs on PATH, builtins and pages. */
function allNames(section?: string): string[] {
    let names = new Set<string>();
    if (section !== '3') {
        for (let name of programNames()) names.add(name);
        for (let name of Object.keys(builtins)) names.add(name);
        for (let name of pagesIn('1')) names.add(name);
    }
    if (section !== '1') for (let name of pagesIn('3')) names.add(name);
    return [...names].sort();
}

export const command = defineCommand({
    name: 'man',
    description: 'Show the manual page of a program, shell builtin or module. Keys: arrows, Space, b, g, G; q quits.',
    options: {
        section: { type: 'string', short: 's', choices: ['1', '3'], description: 'Only this section: 1 programs, 3 modules' },
        apropos: { type: 'boolean', short: 'k', description: 'Search the names and summaries for a word instead' },
    },
    positionals: [{
        name: 'name', required: true,
        description: 'A program, builtin or module (with -k: the word to look for)',
        complete: (partial, ctx) => {
            // -s 3, -s3, --section 3, --section=3 (the last one given counts).
            let section: string | undefined;
            ctx.words.forEach((word, index) => {
                if (word === '-s' || word === '--section') section = ctx.words[index + 1];
                else if (/^-s./.test(word)) section = word.slice(2);
                else if (word.startsWith('--section=')) section = word.slice('--section='.length);
            });
            return allNames(section).filter((name) => name.startsWith(partial));
        },
    }],
    examples: ['man ls', 'man -s 3 fs', 'man -k turtle'],
});

// ── Markdown ──────────────────────────────────────────────────────────────────────

const TEXT: ColorIndex = ColorIndex.WHITE;
const HEADING: ColorIndex = ColorIndex.YELLOW;
const CODE: ColorIndex = ColorIndex.LIGHT_BLUE;

/** Inline Markdown: `code` and **strong** (coloured), links as their text, emphasis dropped. */
function inline(text: string, color = TEXT): Span[] {
    let spans: Span[] = [];
    let pattern = /`([^`]+)`|\*\*([^*]+)\*\*|\[([^\]]+)\]\([^)]*\)|\*([^*\s][^*]*)\*/g;
    let at = 0;
    let match: RegExpExecArray | null;
    while ((match = pattern.exec(text)) !== null) {
        if (match.index > at) spans.push({ text: text.slice(at, match.index), color });
        if (match[1] !== undefined) spans.push({ text: match[1], color: CODE });
        else if (match[2] !== undefined) spans.push({ text: match[2], color: ColorIndex.ORANGE });
        else if (match[3] !== undefined) spans.push({ text: match[3], color });
        else spans.push({ text: match[4]!, color });
        at = pattern.lastIndex;
    }
    if (at < text.length) spans.push({ text: text.slice(at), color });
    return spans;
}

/** Render Markdown to lines `width` columns wide: headings, paragraphs, lists, code blocks, tables (as they are). */
function renderMarkdown(markdown: string, width: number): Line[] {
    let lines: Line[] = [];
    let rows = markdown.replace(/\r/g, '').split('\n');
    let paragraph: string[] = [];
    let flush = () => {
        if (paragraph.length === 0) return;
        let text = paragraph.join(' ');
        let bullet = /^(\s*)([-*+]|\d+\.) +/.exec(text);
        if (bullet !== null) {
            let indent = 2 + bullet[1]!.length;
            let marker = bullet[2] === '-' || bullet[2] === '*' || bullet[2] === '+' ? '•' : bullet[2]!;
            let wrapped = wrapSpans([{ text: ' '.repeat(indent) + marker + ' ' }, ...inline(text.slice(bullet[0].length))],
                width, indent + marker.length + 1);
            lines.push(...wrapped);
        } else {
            lines.push(...wrapSpans([{ text: '  ' }, ...inline(text)], width, 2));
        }
        paragraph = [];
    };
    for (let i = 0; i < rows.length; i++) {
        let row = rows[i]!;
        if (/^```/.test(row)) {
            flush();
            for (i++; i < rows.length && !/^```/.test(rows[i]!); i++) lines.push([{ text: '    ' + rows[i], color: CODE }]);
            continue;
        }
        let heading = /^(#{1,6}) +(.*)$/.exec(row);
        if (heading !== null) {
            flush();
            if (lines.length > 0 && lines[lines.length - 1]!.length > 0) lines.push([]);
            let title = heading[1]!.length <= 2 ? heading[2]!.toUpperCase() : heading[2]!;
            lines.push(...wrapSpans(inline(title, HEADING).map((s) => ({ ...s, color: HEADING })), width));
            continue;
        }
        if (row.trim() === '') {
            flush();
            if (lines.length > 0 && lines[lines.length - 1]!.length > 0) lines.push([]);
            continue;
        }
        if (/^ {4}|^\t|^\|/.test(row)) {
            flush();
            lines.push([{ text: (row.startsWith('|') ? '  ' : '') + row.replace(/^\t/, '    '), color: row.startsWith('|') ? TEXT : CODE }]);
            continue;
        }
        // A list item starts a paragraph of its own; continuation rows join the current one.
        if (/^\s*([-*+]|\d+\.) +/.test(row)) flush();
        paragraph.push(paragraph.length === 0 ? row.replace(/\s+$/, '') : row.trim());
    }
    flush();
    while (lines.length > 0 && lines[lines.length - 1]!.length === 0) lines.pop();
    return lines;
}

/** A command's help text as lines: section titles ("Options:") in the heading colour. */
function renderHelp(text: string): Line[] {
    return text.split('\n').map((row) => /^[A-Z][A-Za-z ]*:$/.test(row) || /^Usage:/.test(row)
        ? [{ text: row, color: HEADING }] : [{ text: row, color: TEXT }]);
}

// ── Pages ─────────────────────────────────────────────────────────────────────────

interface Page {
    title: string;
    render(width: number): Line[];
}

function readPage(path: string): string | undefined {
    try {
        return fs.readFileSync(path, 'utf8') as string;
    } catch {
        return undefined;
    }
}

function findPage(name: string, section: string | undefined): Page | undefined {
    if (section !== '3') {
        let builtin = builtins[name];
        let metadata = builtin !== undefined ? builtin.command : commandOf(name);
        let markdown = /^[\w.-]+$/.test(name) ? readPage(`${DIRS[1]}/${name}.md`) : undefined;
        if (metadata !== undefined || markdown !== undefined) {
            let label = builtin !== undefined ? `${name}(1, bash builtin)` : `${name}(1)`;
            return {
                title: label,
                render: (width) => {
                    let lines: Line[] = [];
                    if (metadata !== undefined) lines.push(...renderHelp(metadata.help(name, width)));
                    if (markdown !== undefined) {
                        if (lines.length > 0) lines.push([]);
                        lines.push(...renderMarkdown(markdown, width));
                    }
                    return lines;
                },
            };
        }
    }
    if (section !== '1' && /^[\w.-]+$/.test(name)) {
        let markdown = readPage(`${DIRS[3]}/${name}.md`);
        if (markdown !== undefined) return { title: `${name}(3)`, render: (width) => renderMarkdown(markdown!, width) };
    }
    return undefined;
}

/** The first sentence of a page: its first paragraph line that is not a heading. */
function summaryOf(markdown: string): string {
    for (let row of markdown.split('\n')) {
        let text = row.trim();
        if (text !== '' && !text.startsWith('#') && !text.startsWith('```')) return text.replace(/[`*]/g, '');
    }
    return '';
}

function apropos(word: string, section: string | undefined): number {
    let needle = word.toLowerCase();
    let found: string[] = [];
    let seen = new Set<string>();
    if (section !== '3') {
        for (let key of Object.keys(manifestEntries())) {
            let name = key.replace(/^.*\//, '');
            let description = manifestEntries()[key]!.definition.description ?? '';
            seen.add(name);
            if ((name + ' ' + description).toLowerCase().includes(needle)) found.push(`${name} (1) - ${description}`);
        }
        for (let name of Object.keys(builtins)) {
            let description = builtins[name]!.command.description ?? '';
            if (!seen.has(name) && (name + ' ' + description).toLowerCase().includes(needle)) {
                found.push(`${name} (1) - ${description}`);
            }
        }
    }
    if (section !== '1') {
        for (let name of pagesIn('3')) {
            let summary = summaryOf(readPage(`${DIRS[3]}/${name}.md`) ?? '');
            if ((name + ' ' + summary).toLowerCase().includes(needle)) found.push(`${name} (3) - ${summary}`);
        }
    }
    if (found.length === 0) {
        console.error(`${word}: nothing appropriate.`);
        return 1;
    }
    for (let line of found.sort()) console.log(line);
    return 0;
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let name = args.positionals.name;
    let section = args.get('section');
    if (args.get('apropos')) {
        process.exitCode = apropos(name, section);
        return;
    }
    let found = findPage(name, section);
    if (found === undefined) {
        console.error(section === undefined ? `man: no manual entry for ${name}` : `man: no entry for ${name} in section ${section}`);
        process.exitCode = 1;
        return;
    }
    page(found.title, found.render);
}
