// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The syntax highlighter of vi and edit (/rom/lang/js/lib/internal/syntax). Run by StdioLibraryTest.

import * as prelude from './prelude';

const eq = prelude.eq;

interface Span { start: number; end: number; kind: string }
interface Language { name: string; line(text: string, state: string): { spans: Span[]; state: string } }
interface Highlighter { spans(first: number, last: number, line: (i: number) => string): Span[][] }

// A plain require: an import would compile the ROM source into this test.
const syntax = require('/rom/lang/js/lib/internal/syntax/index') as {
    languageNamed(name: string): Language | undefined;
    detectLanguage(path: string | undefined, firstLine?: string): Language | undefined;
    Highlighter: new (language: Language) => Highlighter;
};

/** Each line of `lines` in language `name` as its spans: `kind:text`, plain text left out; lines joined with ' | '. */
function show(name: string, ...lines: string[]): string {
    let language = syntax.languageNamed(name)!;
    let state = '';
    return lines.map((text) => {
        let result = language.line(text, state);
        state = result.state;
        return result.spans.map((span) => `${span.kind}:${text.slice(span.start, span.end)}`).join(' ');
    }).join(' | ');
}

// ── JavaScript and TypeScript ───────────────────────────────────────────────────────────────────────────────────────

eq(show('js', "const x = 'a' + 1; // note"), "keyword:const string:'a' constant:1 comment:// note");
eq(show('js', 'a /* one', 'two */ b'), 'comment:/* one | comment:two */', 'a block comment over two lines');
eq(show('js', 'let s = `a ${b + "c"} d', 'e`;'),
    'keyword:let string:`a  special:${ string:"c" special:} string: d | string:e`', 'a template literal');
eq(show('js', 'let r = /a+/g; x = a / b / c'), 'keyword:let regex:/a+/g', 'a regex, then divisions');
eq(show('js', 'return /x/.test(y)'), 'keyword:return regex:/x/', 'a regex after return');
eq(show('js', 'x.default = new Map(), MAX_SIZE'), 'keyword:new type:Map constant:MAX_SIZE', 'a property is no keyword');
eq(show('js', '0x1F + 1e-5 + 10n'), 'constant:0x1F constant:1e-5 constant:10n');
eq(show('js', "let s = 'a\\", "b' + c"), "keyword:let string:'a\\ | string:b'", 'a string continued with a backslash');
eq(show('ts', 'interface A { n: number }'), 'keyword:interface type:A type:number');
eq(show('js', 'interface A { n: number }'), 'type:A', 'TypeScript keywords only in TypeScript');

// ── JSON, shell, Markdown ───────────────────────────────────────────────────────────────────────────────────────────

eq(show('json', '{ "a": "b", "n": -1.5, "t": true } // c'),
    'keyword:"a" string:"b" keyword:"n" constant:-1.5 keyword:"t" constant:true comment:// c');
eq(show('sh', 'if [ "$x" = 1 ]; then # done'), 'keyword:if string:" special:$x string:" keyword:then comment:# done');
eq(show('sh', "echo 'a", "b' a#b ${HOME}"), "string:'a | string:b' special:${HOME}", 'a quote over two lines');
eq(show('sh', 'NAME=value cmd $(date) `ls`'), 'special:NAME special:$( special:`ls`');
eq(show('md', '# Title', '- item *em* `code`', '```js', 'let x', '```', '[link](url) **bold**'),
    'keyword:# Title | special:- type:*em* string:`code` | special:```js | string:let x | special:``` '
    + '| special:[link](url) type:**bold**');
eq(show('md', 'a <!-- b', 'c --> d'), 'comment:<!-- b | comment:c -->');

// ── Languages by file ───────────────────────────────────────────────────────────────────────────────────────────────

let detect = (path: string | undefined, first?: string) => syntax.detectLanguage(path, first)?.name;
eq(detect('/a/b.ts'), 'typescript');
eq(detect('/a/b.MJS'), 'javascript');
eq(detect('tsconfig.json'), 'json');
eq(detect('/notes.md'), 'markdown');
eq(detect('/bin/run', '#!/bin/bash'), 'sh');
eq(detect('tool', '#!/usr/bin/env node'), 'javascript');
eq(detect('notes.txt'), undefined);
eq(detect(undefined), undefined);
eq(syntax.languageNamed('BASH')?.name, 'sh');

// ── The highlighter works out only lines that changed ───────────────────────────────────────────────────────────────

let calls = 0;
let js = syntax.languageNamed('js')!;
let counting: Language = { name: 'counting', line: (text, state) => { calls++; return js.line(text, state); } };
let text = ['/* a', 'b', 'c */ d', 'e'];
let highlighter = new syntax.Highlighter(counting);
let kinds = (spans: Span[][]) => spans.map((line) => line.map((span) => span.kind).join(',')).join('|');
eq(kinds(highlighter.spans(1, 3, (i) => text[i])), 'comment|comment|');
eq(calls, 4, 'every line up to the last one shown');
calls = 0;
highlighter.spans(0, 3, (i) => text[i]);
eq(calls, 0, 'nothing changed');
text[3] = 'f';
highlighter.spans(0, 3, (i) => text[i]);
eq(calls, 1, 'one line changed');
calls = 0;
text[0] = 'x';
eq(kinds(highlighter.spans(0, 3, (i) => text[i])), '||regex|', 'the lines after it, whose start changed');
eq(calls, 3);
