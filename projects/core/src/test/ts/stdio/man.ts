// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// man's pages come from the directories on MANPATH. StdioLibraryTest mounts a second manual directory /extra/man (a
// topic page `topic` and the module page `extra`). Run by StdioLibraryTest.

import * as prelude from './prelude';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

const PATH = '/rom/os/bin:/rom/bin';
const ENV = { PATH, MANPATH: '/rom/man:/extra/man' };

/** Run man with `args` (output to a pipe, so plain text). */
function man(args: string[], env: Record<string, string> = ENV): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/os/bin/man', args, { stdio: 'pipe', env });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

function shows(args: string[], ...parts: string[]): string {
    let result = man(args);
    eq(result.err, '', args.join(' '));
    eq(result.status, 0, args.join(' '));
    for (let part of parts) assert(result.out.includes(part), `man ${args.join(' ')}: no ${JSON.stringify(part)} in\n${result.out}`);
    return result.out;
}

function missing(args: string[], message: string, env: Record<string, string> = ENV): void {
    let result = man(args, env);
    eq(result.status, 1, args.join(' '));
    eq(result.err, message, args.join(' '));
}

// ── Section 1: a program's metadata, then its page ─────────────────────────────────────────────────────────────────
shows(['ls'], 'Usage: ls');
shows(['bash'], 'Usage: bash');
shows(['which'], 'bash builtin');

// ── Pages from MANPATH ─────────────────────────────────────────────────────────────────────────────────────────────
shows(['topic'], 'A topic page');
missing(['topic'], 'man: no manual entry for topic\n', { PATH, MANPATH: '/rom/man' });

// ── Section 3: modules ─────────────────────────────────────────────────────────────────────────────────────────────
shows(['-s', '3', 'fs'], 'Files and directories');
shows(['-s', '3', 'extra'], 'An extra module');
missing(['-s', '3', 'extra'], 'man: no entry for extra in section 3\n', { PATH, MANPATH: '/rom/man' });
// Without MANPATH: the ROM's default.
eq(man(['-s', '3', 'fs'], { PATH }).status, 0, 'default MANPATH');
eq(man(['-s', '3', 'extra'], { PATH }).status, 1, 'default MANPATH: only the ROM');

// ── No language option ─────────────────────────────────────────────────────────────────────────────────────────────
eq(man(['-L', 'lua', 'ls']).status, 2, 'man -L');

// ── -k: the same pages ─────────────────────────────────────────────────────────────────────────────────────────────
let apropos = shows(['-k', 'Files and directories']);
assert(/^fs \(3\) - Files and directories/m.test(apropos), apropos);
assert(/^extra \(3\) - An extra module/m.test(shows(['-k', 'extra module'])), 'man -k extra module');
assert(/^ls \(1\) - /m.test(shows(['-k', '-s', '1', 'ls'])), 'man -k ls');

console.log('man: ok');
