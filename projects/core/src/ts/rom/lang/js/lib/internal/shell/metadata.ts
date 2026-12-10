// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/shell/metadata.ts — a program's command metadata (#79): its exported `command`
// (util.defineCommand), for Tab completion, `help` and `man`.
//
// ROM programs are described by a manifest the build generates from their sources (/rom/commands.json: each
// program's definition as JSON, `"dynamic": true` when it has functions — custom completion or validation — that only
// the module itself has). Other programs are loaded with a side-effect-free require: only a file whose source
// exports `command` is loaded (its top-level code must only define things), and the result is cached until the file
// changes. Programs that only run top-level code have no metadata.

import fs from 'fs';
import { resolve } from 'path';
import { defineCommand, isCommand } from '/rom/lang/js/lib/internal/util/command';
import { findProgram } from '/rom/lang/js/lib/internal/path';

/** Where the build puts the manifest of the ROM's programs. */
export const MANIFEST = '/rom/commands.json';

interface ManifestEntry {
    definition: CommandDefinition;
    dynamic?: boolean;
}

let manifest: Record<string, ManifestEntry> | undefined;
const fromManifest = new Map<string, Command>();
const loaded = new Map<string, { modified: number; command: Command | undefined }>();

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

/** The command metadata of the program at `path` (resolved, with or without `.js`), if it has any. */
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
    let file = fs.existsSync(key + '.js') ? key + '.js' : key;
    let stat = fs.statSync(file, { throwIfNoEntry: false });
    if (stat === undefined || stat.isDirectory()) return undefined;
    let cached = loaded.get(file);
    if (cached !== undefined && cached.modified === stat.mtimeMs) return cached.command;
    let command: Command | undefined;
    try {
        let source = fs.readFileSync(file, 'utf8') as string;
        // An ES module (the ROM, user programs) or CommonJS (user programs). Loaded synchronously, as completion is:
        // require.uncached evaluates a fresh instance of the module (Phase 18.5).
        if (/\bexports\.command\b|\bexport\s+(?:const|let|var)\s+command\b|\bexport\s*\{[^}]*\bcommand\b/.test(source)) {
            let mod = require.uncached(file) as { command?: unknown };
            if (isCommand(mod.command)) command = mod.command as unknown as Command;
        }
    } catch {
        command = undefined;
    }
    loaded.set(file, { modified: stat.mtimeMs, command });
    return command;
}

/** The command metadata of a program on PATH (or a path), if it has any. */
export function commandOf(name: string): Command | undefined {
    let path = name.includes('/') ? name : findProgram(name);
    return path === undefined ? undefined : commandAt(path);
}
