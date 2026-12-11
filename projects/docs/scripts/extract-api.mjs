// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The language models of the API reference (build/api): TypeScript's from the types package (extract-ts.mjs), then
// Lua's from its extracted stubs, laid out as TypeScript's (lua-api.mjs). One task writes both, as Lua's model needs
// TypeScript's and the task's output directory is written afresh.
//
// Usage: node extract-api.mjs <types package> <output directory> <lua.json of extract-lua.mjs> <parity-exceptions.json>

import { execFileSync } from 'node:child_process';
import path from 'node:path';
import process from 'node:process';
import { fileURLToPath } from 'node:url';

const [packageDir, outDir, luaFile, exceptionsFile] = process.argv.slice(2).map((p) => path.resolve(p));
const scripts = path.dirname(fileURLToPath(import.meta.url));
const run = (script, ...args) => execFileSync(process.execPath, [path.join(scripts, script), ...args], { stdio: 'inherit' });

const tsFile = path.join(outDir, 'ts.json');
run('extract-ts.mjs', packageDir, tsFile);
run('lua-api.mjs', luaFile, tsFile, exceptionsFile, path.join(outDir, 'lua.json'));
