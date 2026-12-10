// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Type-checks the example project (its tsconfig extends the packed package's) and asks the language service, as an
// editor does on hover, for the documentation of a few functions. Usage: node check-example.mjs <example directory>

import ts from 'typescript';
import path from 'node:path';
import process from 'node:process';

const root = path.resolve(process.argv[2]);
const host = { ...ts.sys, onUnRecoverableConfigFileDiagnostic: (d) => fail([d]) };
const config = ts.getParsedCommandLineOfConfigFile(path.join(root, 'tsconfig.json'), {}, host);
const formatHost = { getCanonicalFileName: (f) => f, getCurrentDirectory: () => root, getNewLine: () => '\n' };

function fail(diagnostics) {
    console.error(ts.formatDiagnosticsWithColorAndContext(diagnostics, formatHost));
    process.exit(1);
}

if (config.errors.length > 0) fail(config.errors);

const files = new Map(config.fileNames.map((f) => [f, ts.sys.readFile(f)]));
const service = ts.createLanguageService({
    getCompilationSettings: () => config.options,
    getScriptFileNames: () => config.fileNames,
    getScriptVersion: () => '1',
    getScriptSnapshot: (f) => {
        let text = files.get(f) ?? ts.sys.readFile(f);
        return text === undefined ? undefined : ts.ScriptSnapshot.fromString(text);
    },
    getCurrentDirectory: () => root,
    getDefaultLibFileName: (options) => ts.getDefaultLibFilePath(options),
    fileExists: ts.sys.fileExists,
    readFile: ts.sys.readFile,
    readDirectory: ts.sys.readDirectory,
    directoryExists: ts.sys.directoryExists,
    getDirectories: ts.sys.getDirectories,
});

const program = service.getProgram();
const diagnostics = ts.getPreEmitDiagnostics(program);
if (diagnostics.length > 0) fail(diagnostics);

// A project may raise `lib`: the package must not declare what a newer library declares too.
const esnext = ts.createProgram(config.fileNames, { ...config.options, lib: ['lib.esnext.d.ts'] });
const esnextDiagnostics = ts.getPreEmitDiagnostics(esnext);
if (esnextDiagnostics.length > 0) fail(esnextDiagnostics);

// [file, the text whose last occurrence is hovered, a word the documentation must contain]
const hovers = [
    ['src/readme.ts', 'readFileSync', 'file'],
    ['src/readme.ts', 'forward', 'forward'],
    ['src/readme.ts', 'fetch', 'fetch'],
    ['src/tunnel.ts', 'defineCommand', 'command'],
    ['src/tunnel.ts', 'find', 'device'],
    ['src/clock.ts', 'epoch', 'epoch'],
    ['src/net.ts', 'question', ''],
];

let problems = [];
for (const [file, text, word] of hovers) {
    const fileName = path.join(root, file);
    const offset = files.get(fileName)?.lastIndexOf(text) ?? -1;
    if (offset < 0) {
        problems.push(`${file}: no "${text}"`);
        continue;
    }
    const info = service.getQuickInfoAtPosition(fileName, offset);
    const doc = ts.displayPartsToString(info?.documentation ?? []);
    if (doc === '' || !doc.toLowerCase().includes(word)) {
        problems.push(`${file}: hover over "${text}" shows ${JSON.stringify(doc)}, expected documentation with "${word}"`);
    }
}

if (problems.length > 0) {
    console.error(problems.join('\n'));
    process.exit(1);
}
console.log(`${config.fileNames.length} files type-checked, ${hovers.length} hovers documented`);
