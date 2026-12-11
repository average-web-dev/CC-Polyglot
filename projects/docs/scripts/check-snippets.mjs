// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Type-checks the TypeScript and JavaScript code blocks of the hand-written pages against the types a program gets
// (the @cc-polyglot/types package), so that examples break when the API changes under them.
//
// Usage: node check-snippets.mjs <types package directory> <work directory> <pages directory>...
//
// Every ```ts / ```js block is a module of its own (`export {}` is added), written to <work>/<page>/snippet-<n>.<ext>.
// The fence's info string may add:
// - `no-check`: the block is not checked (pseudo code, a fragment);
// - `file=<path>`: the block is the file <path> next to the page's other blocks, so that one block can import
//   another (`import { banner } from './lib/banner.js'` with a block `file=lib/banner.js`).

import ts from 'typescript';
import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [packageDir, workDir, ...pageDirs] = process.argv.slice(2).map((p) => path.resolve(p));
const LANGUAGES = { ts: 'ts', typescript: 'ts', js: 'js', javascript: 'js' };

/** Every Markdown file below `dir`. */
function pages(dir) {
    return fs.readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
        const file = path.join(dir, entry.name);
        if (entry.isDirectory()) return entry.name.startsWith('.') || entry.name === 'public' ? [] : pages(file);
        return entry.name.endsWith('.md') ? [file] : [];
    });
}

/** The checked code blocks of a page: { lang, name, code, line (1-based line of the first code line), indent }. */
function blocks(text) {
    const lines = text.split('\n');
    const found = [];
    for (let i = 0; i < lines.length; i++) {
        const open = /^(\s*)(`{3,}|~{3,})\s*(\w*)(.*)$/.exec(lines[i]);
        if (open === null) continue;
        const [, indent, fence, lang, info] = open;
        let end = i + 1;
        while (end < lines.length && !lines[end].trimStart().startsWith(fence)) end++;
        const language = LANGUAGES[lang.toLowerCase()];
        const words = info.trim().split(/\s+/);
        if (language !== undefined && !words.includes('no-check')) {
            const file = words.find((word) => word.startsWith('file='))?.slice('file='.length);
            const code = lines.slice(i + 1, end).map((line) => line.startsWith(indent) ? line.slice(indent.length) : line);
            found.push({ language, file, code: code.join('\n'), line: i + 2, indent: indent.length });
        }
        i = end;
    }
    return found;
}

fs.rmSync(workDir, { recursive: true, force: true });
const origins = new Map(); // snippet file → { page, line }
for (const [index, pagesDir] of pageDirs.entries()) for (const page of fs.existsSync(pagesDir) ? pages(pagesDir) : []) {
    const relative = path.join(String(index), path.relative(pagesDir, page).replace(/\.md$/, ''));
    blocks(fs.readFileSync(page, 'utf8')).forEach((block, index) => {
        const name = block.file ?? `snippet-${index + 1}.${block.language}`;
        const file = path.join(workDir, relative, name);
        fs.mkdirSync(path.dirname(file), { recursive: true });
        fs.writeFileSync(file, block.code + '\nexport {};\n');
        origins.set(file, { page: path.relative(process.cwd(), page), line: block.line });
    });
}

const packageConfig = ts.readConfigFile(path.join(packageDir, 'tsconfig.json'), ts.sys.readFile);
if (packageConfig.error) throw new Error(ts.flattenDiagnosticMessageText(packageConfig.error.messageText, '\n'));
const { options, errors } = ts.convertCompilerOptionsFromJson(
    { ...packageConfig.config.compilerOptions, types: [], noEmit: true, allowJs: true, checkJs: true, skipLibCheck: true },
    workDir,
);
if (errors.length > 0) throw new Error(errors.map((e) => ts.flattenDiagnosticMessageText(e.messageText, '\n')).join('\n'));

const program = ts.createProgram([path.join(packageDir, 'index.d.ts'), ...origins.keys()], options);
const problems = ts.getPreEmitDiagnostics(program).map((diagnostic) => {
    const message = ts.flattenDiagnosticMessageText(diagnostic.messageText, '\n');
    const origin = diagnostic.file && origins.get(path.resolve(diagnostic.file.fileName));
    if (diagnostic.file === undefined || origin === undefined) return message;
    const { line, character } = diagnostic.file.getLineAndCharacterOfPosition(diagnostic.start ?? 0);
    return `${origin.page}:${origin.line + line}:${character + 1}: ${message}`;
});

if (problems.length > 0) {
    console.error(`The code blocks of the pages do not type-check (mark a block that is not meant to with no-check):\n`);
    console.error(problems.join('\n'));
    process.exit(1);
}
console.log(`${origins.size} code blocks type-check.`);
