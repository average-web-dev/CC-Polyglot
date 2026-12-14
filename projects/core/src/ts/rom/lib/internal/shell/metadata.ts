// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/shell/metadata.ts — a program's command metadata (#79): its exported `command`
// (util.defineCommand), for Tab completion, `help` and `man`.
//
// Where a program's metadata comes from, in this order (as on Linux, language-neutral):
//   1. /rom/commands.json, the manifest the build generates from the ROM's sources (each program's definition as
//      JSON, `"dynamic": true` when it has functions — custom completion or validation — that only the module has);
//   2. /etc/completions/<name>.json, an entry of the same form a program left there (the `complete` builtin runs it
//      with POLYGLOT_COMPLETE=definition);
//   3. a JavaScript program exporting `command`, loaded with a side-effect-free require (its top-level code must only
//      define things), cached until the file changes;
//   4. any other program whose source mentions defineCommand, run in completion mode for each completion
//      (POLYGLOT_COMPLETE=candidates, the words as its arguments: `command.parse()` prints the candidates and exits),
//      with a time limit. Before parse(), such a program must only define things.
// A dynamic entry of 1 or 2 completes as 3 or 4 do. Programs without a definition have no metadata.

import fs from 'fs';
import { basename, resolve } from 'path';
import { spawn } from 'child_process';
import { COMPLETE_ENV, COMPLETE_HIDDEN_ENV, defineCommand, isCommand } from '/rom/lib/internal/util/command';
import { findProgram } from '/rom/lib/internal/path';
import { Dir } from '/rom/lib/internal/constants';

/** Where the build puts the manifest of the ROM's programs. */
export const MANIFEST = '/rom/commands.json';

/** Where programs leave their definition for completion: `<name>.json`, a manifest entry. */
export const COMPLETIONS_DIR = `${Dir.ETC}/completions`;

export { COMPLETE_ENV, COMPLETE_HIDDEN_ENV };

/** How long a program in completion mode may take before it is killed (and has no candidates). */
export const COMPLETION_TIMEOUT_MS = 2000;

/** What completes a program's arguments: its command, or the program itself in completion mode. */
export interface Completion {
    complete(words: string[], partial: string, ctx: { cwd: string; showHidden?: boolean }): string[] | Promise<string[]>;
}

interface ManifestEntry {
    definition: CommandDefinition;
    dynamic?: boolean;
}

let manifest: Record<string, ManifestEntry> | undefined;
const fromManifest = new Map<string, Command>();
const loaded = new Map<string, { modified: number; command: Command | undefined }>();
const fromFiles = new Map<string, { modified: number; entry: ManifestEntry | undefined; command?: Command }>();

/** The manifest's entries by program path (without `.js`). */
export function manifestEntries(): Record<string, ManifestEntry> {
    if (manifest === undefined) {
        try {
            manifest = JSON.parse(fs.readFileSync(MANIFEST, 'utf8') as string) as Record<string, ManifestEntry>;
        } catch {
            manifest = {};
        }
    }
    return manifest;
}

/** Build a command from a manifest definition (subcommands are definitions too). */
function fromDefinition(definition: CommandDefinition & { subcommands?: any }): Command {
    let copy: any = { ...definition };
    if (definition.subcommands !== undefined) {
        copy.subcommands = {};
        for (let name of Object.keys(definition.subcommands)) copy.subcommands[name] = fromDefinition(definition.subcommands[name]);
    }
    return defineCommand(copy) as unknown as Command;
}

function base(path: string): string {
    return path.replace(/\.js$/, '');
}

/** A program's name, as its completions file is called: the file name without a language's extension. */
export function programName(path: string): string {
    return basename(path).replace(/\.[A-Za-z0-9]+$/, '');
}

/** The entry of /etc/completions for the program called `name` (cached until the file changes). */
function completionsEntry(name: string): { entry: ManifestEntry; command?: Command } | undefined {
    let file = `${COMPLETIONS_DIR}/${name}.json`;
    let stat = fs.statSync(file, { throwIfNoEntry: false });
    if (stat === undefined || stat.isDirectory()) return undefined;
    let cached = fromFiles.get(file);
    if (cached === undefined || cached.modified !== stat.mtimeMs) {
        let entry: ManifestEntry | undefined;
        try {
            let parsed = JSON.parse(fs.readFileSync(file, 'utf8') as string) as ManifestEntry;
            if (parsed !== null && typeof parsed === 'object' && parsed.definition !== null
                && typeof parsed.definition === 'object') entry = parsed;
        } catch {
            entry = undefined;
        }
        cached = { modified: stat.mtimeMs, entry };
        fromFiles.set(file, cached);
    }
    if (cached.entry === undefined) return undefined;
    if (cached.command === undefined) {
        try {
            cached.command = fromDefinition({ name, ...cached.entry.definition });
        } catch {
            cached.entry = undefined;
            return undefined;
        }
    }
    return cached as { entry: ManifestEntry; command: Command };
}

/** The file of the program at `key` (resolved, without `.js`), if there is one. */
function programFile(key: string): { file: string; modified: number } | undefined {
    let file = fs.existsSync(key + '.js') ? key + '.js' : key;
    let stat = fs.statSync(file, { throwIfNoEntry: false });
    if (stat === undefined || stat.isDirectory()) return undefined;
    return { file, modified: stat.mtimeMs };
}

const JS_COMMAND_EXPORT = /\bexports\.command\b|\bexport\s+(?:const|let|var)\s+command\b|\bexport\s*\{[^}]*\bcommand\b/;

/** A JavaScript program's exported `command`, loaded in this process. */
function loadCommand(file: string, modified: number, source: string): Command | undefined {
    let cached = loaded.get(file);
    if (cached !== undefined && cached.modified === modified) return cached.command;
    let command: Command | undefined;
    try {
        // An ES module (the ROM, user programs) or CommonJS (user programs). Loaded synchronously, as completion is:
        // require.uncached evaluates a fresh instance of the module (Phase 18.5).
        if (JS_COMMAND_EXPORT.test(source)) {
            let mod = require.uncached(file) as { command?: unknown };
            if (isCommand(mod.command)) command = mod.command as unknown as Command;
        }
    } catch {
        command = undefined;
    }
    loaded.set(file, { modified, command });
    return command;
}

function readSource(file: string): string | undefined {
    try {
        return fs.readFileSync(file, 'utf8') as string;
    } catch {
        return undefined;
    }
}

/**
 * The command metadata of the program at `path` (resolved, with or without `.js`), if it has any: from the ROM's
 * manifest, its completions file or (JavaScript) the program's own `command`.
 */
export function commandAt(path: string): Command | undefined {
    // Absolute, so that the require below never sees a bare id (`internal/loop` would be a native module).
    let key = base(resolve(path));
    let entry = manifestEntries()[key];
    if (entry !== undefined && !entry.dynamic) {
        let command = fromManifest.get(key);
        if (command === undefined) {
            command = fromDefinition({ name: key.replace(/^.*\//, ''), ...entry.definition });
            fromManifest.set(key, command);
        }
        return command;
    }
    let file = programFile(key);
    let fromFile = completionsEntry(programName(key));
    if (fromFile !== undefined && !fromFile.entry.dynamic) return fromFile.command;
    let source = file === undefined ? undefined : readSource(file.file);
    let command = file === undefined || source === undefined ? undefined : loadCommand(file.file, file.modified, source);
    return command ?? fromFile?.command;
}

/** The command metadata of a program on PATH (or a path), if it has any. */
export function commandOf(name: string): Command | undefined {
    let path = name.includes('/') ? name : findProgram(name);
    return path === undefined ? undefined : commandAt(path);
}

/**
 * Run the program `file` in completion mode: its candidates for `partial` after `words`, or none if it fails or
 * takes longer than {@link COMPLETION_TIMEOUT_MS}.
 */
export function completeByRunning(file: string, words: string[], partial: string,
    ctx: { cwd: string; showHidden?: boolean }): Promise<string[]> {
    return new Promise((done) => {
        let env: Record<string, string> = {};
        for (let [name, value] of Object.entries(process.env)) if (value !== undefined) env[name] = value;
        env[COMPLETE_ENV] = 'candidates';
        if (ctx.showHidden) env[COMPLETE_HIDDEN_ENV] = '1'; else delete env[COMPLETE_HIDDEN_ENV];
        let child;
        try {
            child = spawn(file, [...words, partial], { stdio: 'pipe', cwd: ctx.cwd, env });
        } catch {
            done([]);
            return;
        }
        let out = '';
        child.stdout?.on('data', (chunk: string) => { out += chunk; });
        child.stderr?.on('data', () => { /* dropped */ });
        child.stdin?.end();
        let timer = setTimeout(() => child.kill('SIGKILL'), COMPLETION_TIMEOUT_MS);
        child.on('error', () => {
            clearTimeout(timer);
            done([]);
        });
        child.on('close', (code: number | null) => {
            clearTimeout(timer);
            done(code === 0 ? out.split('\n').filter((line) => line !== '') : []);
        });
    });
}

/**
 * What completes the arguments of the program at `path`: its command (see {@link commandAt}), else the program in
 * completion mode if its source mentions defineCommand. Undefined if neither.
 */
export function completionAt(path: string): Completion | undefined {
    let key = base(resolve(path));
    let command = commandAt(path);
    // A dynamic completions file stands in for the command only where its functions are not needed (help, man).
    let fromFile = completionsEntry(programName(key));
    let incomplete = fromFile?.entry.dynamic === true && command === fromFile.command;
    if (command !== undefined && !incomplete) return command;
    let file = programFile(key);
    let source = file === undefined ? undefined : readSource(file.file);
    if (file === undefined || source === undefined || !/\bdefineCommand\b/.test(source)) return command;
    return { complete: (words, partial, ctx) => completeByRunning(file.file, words, partial, ctx) };
}

/** {@link completionAt} for a program on PATH (or a path). */
export function completionOf(name: string): Completion | undefined {
    let path = name.includes('/') ? name : findProgram(name);
    return path === undefined ? undefined : completionAt(path);
}
