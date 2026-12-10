// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// man's pages come from the current language only (19.0b). StdioLibraryTest mounts a second language `lua` into the
// ROM (/rom/lang/lua: a program `hello`, pages `hello`, `ls` and the module page `fs`) and a language-free topic page
// (/rom/man/topic.md). Run by StdioLibraryTest.

import * as prelude from './prelude';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

const PATH = '/rom/lang/js/os/bin:/rom/lang/js/bin:/rom/lang/lua/bin';
const ENV = { PATH, MANPATH: '/rom/man:/rom/lang/js/man' };

/** Run man with `args` (output to a pipe, so plain text). */
function man(args: string[], env: Record<string, string> = ENV): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/os/bin/man', args, { stdio: 'pipe', env });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

function shows(args: string[], ...parts: string[]): string {
    let result = man(args);
    eq(result.err, '', args.join(' '));
    eq(result.status, 0, args.join(' '));
    for (let part of parts) assert(result.out.includes(part), `man ${args.join(' ')}: no ${JSON.stringify(part)} in\n${result.out}`);
    return result.out;
}

function lacks(out: string, part: string, what: string): void {
    assert(!out.includes(part), `${what}: unexpected ${JSON.stringify(part)} in\n${out}`);
}

function missing(args: string[], message: string, env: Record<string, string> = ENV): void {
    let result = man(args, env);
    eq(result.status, 1, args.join(' '));
    eq(result.err, message, args.join(' '));
}

// ── Section 1: the language of the program PATH would run ──────────────────────────────────────────────────────────
// ls is a js program: js's page (its metadata), never Lua's.
lacks(shows(['ls'], 'Usage: ls'), "Lua's ls", 'man ls');
// hello is a lua program: Lua's page, though Lua's directory is not on MANPATH.
shows(['hello'], 'Greets in Lua');
// Without the program on PATH, Lua's page is not reachable.
missing(['hello'], 'man: no manual entry for hello\n', { PATH: '/rom/lang/js/os/bin', MANPATH: ENV.MANPATH });
// Other languages' directories on MANPATH are not read either.
missing(['hello'], 'man: no manual entry for hello\n',
    { PATH: '/rom/lang/js/os/bin', MANPATH: '/rom/man:/rom/lang/js/man:/rom/lang/lua/man' });
// The js program's page from js's directory.
shows(['bash'], 'Usage: bash');

// ── Language-free pages ────────────────────────────────────────────────────────────────────────────────────────────
shows(['topic'], 'A language-free topic');
missing(['topic'], 'man: no manual entry for topic\n', { PATH, MANPATH: '/rom/lang/js/man' });

// ── Section 3: the main language's modules only ────────────────────────────────────────────────────────────────────
lacks(shows(['-s', '3', 'fs'], 'Files and directories'), "Lua's file system", 'man -s 3 fs');
lacks(man(['-s', '3', 'fs'], { PATH, MANPATH: '/rom/lang/lua/man:/rom/lang/js/man' }).out, "Lua's file system",
    'lua first on MANPATH');
missing(['-s', '3', 'fs'], 'man: no entry for fs in section 3\n', { PATH, MANPATH: '/rom/man:/rom/lang/lua/man' });
// Without MANPATH: the ROM's default.
eq(man(['-s', '3', 'fs'], { PATH }).status, 0, 'default MANPATH');

// ── No language option ─────────────────────────────────────────────────────────────────────────────────────────────
eq(man(['-L', 'lua', 'ls']).status, 2, 'man -L');

// ── -k: the same pages ─────────────────────────────────────────────────────────────────────────────────────────────
let apropos = shows(['-k', 'Files and directories']);
assert(/^fs \(3\) - Files and directories/m.test(apropos), apropos);
lacks(apropos, "Lua's", 'man -k');
eq(man(['-k', "Lua's"]).status, 1, "man -k Lua's");
assert(/^ls \(1\) - /m.test(shows(['-k', '-s', '1', 'ls'])), 'man -k ls');

console.log('man: ok');
