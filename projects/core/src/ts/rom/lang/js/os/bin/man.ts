// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/os/bin/man.ts — manual pages.
//
//   man <name>          a program's page (section 1: its `command` metadata — usage, arguments, options, examples —
//                       then <dir>/<name>.md), else a module's (section 3: <dir>/lib/<name>.md)
//   man -s 3 <name>     only that section (`man -s 3 config`: the module, not the program)
//   man -k <word>       the programs and modules whose name or summary contains the word
//
// Pages come from the current language only. A program's page is in its language's directory (/rom/lang/<id>/man; the
// program PATH would run decides); other pages (topics, builtins) are in the directories on MANPATH (internal/path:
// language-free /rom/man, then the main language's), modules' pages in the main language's `lib/`.
//
// Pages are Markdown, shown paged on a terminal (internal/pager) and as plain text in a pipe.

import fs from 'fs';
import { defineCommand } from 'util';
import { ColorIndex } from '/rom/lang/js/lib/term';
import { page, wrapSpans, type Line, type Span } from '/rom/lang/js/lib/internal/pager';
import { commandAt, manifestEntries } from '/rom/lang/js/lib/internal/shell/metadata';
import { builtins } from '/rom/lang/js/lib/internal/shell/builtins';
import { MAIN_LANGUAGE, findProgram, languageOf, manDirOf, manDirs, programNames } from '/rom/lang/js/lib/internal/path';

type Section = '1' | '3';

/**
 * The directories on MANPATH that man reads for `section`: language-free ones and the main language's for section 1,
 * only the main language's for modules. Other languages' pages are not reachable this way.
 */
function dirsFor(section: Section): string[] {
    return manDirs().map((dir) => dir.replace(/\/+$/, '')).filter((dir) => {
        let lang = languageOf(dir);
        return lang === MAIN_LANGUAGE || (section === '1' && lang === undefined);
    });
}

function pagePath(dir: string, section: Section, name: string): string {
    return `${dir}${section === '3' ? '/lib' : ''}/${name}.md`;
}

function pagesIn(dir: string, section: Section): string[] {
    try {
        return (fs.readdirSync(section === '3' ? dir + '/lib' : dir) as string[])
            .filter((name) => name.endsWith('.md')).map((name) => name.slice(0, -3));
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
        for (let dir of dirsFor('1')) for (let name of pagesIn(dir, '1')) names.add(name);
    }
    if (section !== '1') for (let dir of dirsFor('3')) for (let name of pagesIn(dir, '3')) names.add(name);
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

/** The first of `dirs` with a page of `name` in `section`. */
function pageIn(dirs: string[], section: Section, name: string): string | undefined {
    for (let dir of dirs) {
        let markdown = readPage(pagePath(dir, section, name));
        if (markdown !== undefined) return markdown;
    }
    return undefined;
}

function findPage(name: string, section: string | undefined): Page | undefined {
    let named = /^[\w.-]+$/.test(name);
    if (section !== '3') {
        let builtin = builtins[name];
        let program = builtin !== undefined ? undefined : name.includes('/') ? name : findProgram(name);
        let metadata = builtin !== undefined ? builtin.command : program !== undefined ? commandAt(program) : undefined;
        // A ROM program's page is only in its language's directory.
        let lang = program !== undefined ? languageOf(program) : undefined;
        let markdown = named ? pageIn(lang !== undefined ? [manDirOf(lang)] : dirsFor('1'), '1', name) : undefined;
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
    if (section !== '1' && named) {
        const markdown = pageIn(dirsFor('3'), '3', name);
        if (markdown !== undefined) return { title: `${name}(3)`, render: (width) => renderMarkdown(markdown, width) };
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
        let entries = manifestEntries();
        for (let key of Object.keys(entries)) {
            let name = key.replace(/^.*\//, '');
            let description = entries[key]!.definition.description ?? '';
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
        let listed = new Set<string>();
        for (let dir of dirsFor('3')) {
            for (let name of pagesIn(dir, '3')) {
                if (listed.has(name)) continue;
                listed.add(name);
                let summary = summaryOf(readPage(pagePath(dir, '3', name)) ?? '');
                if ((name + ' ' + summary).toLowerCase().includes(needle)) found.push(`${name} (3) - ${summary}`);
            }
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
