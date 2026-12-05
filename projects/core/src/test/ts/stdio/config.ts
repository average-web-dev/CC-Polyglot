// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The config module (typed, validated values persisted in /etc/<name>.json, change events) and the config program,
// and the keys the ROM defines itself. Run by StdioLibraryTest.

import * as prelude from './prelude';
import config from 'config';
import fs from 'fs';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

// The programs need `env` (bash) from /rom/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

function throwsCode(fn: () => void, code: string, message: string): void {
    try { fn(); } catch (error: any) { eq(error.code, code, message + ': code'); return; }
    assert(false, message + ': did not throw');
}

const cfg = config.define('demo', {
    timeout: { type: 'number', default: 2, min: 0, max: 60, description: 'Seconds to wait.' },
    count: { type: 'number', default: 3, integer: true },
    name: { type: 'string', default: 'x', enum: ['x', 'y'] },
    verbose: { type: 'boolean', default: false },
    tags: { type: 'array', items: 'string', default: ['a'] },
    map: { type: 'object', values: 'number', default: {} },
    odd: { type: 'any', default: 1, validate: (v) => (typeof v === 'number' && v % 2 === 1 ? undefined : 'must be odd') },
});

// defaults, nothing on disk
eq(cfg.get('timeout'), 2);
eq(cfg.has('timeout'), false);
eq(fs.existsSync('/etc/demo.json'), false);
eq(config.get('demo.timeout'), 2);
eq(config.names().indexOf('demo') >= 0, true);

// set / persist / unset
cfg.set('timeout', 5);
eq(cfg.get('timeout'), 5);
eq(cfg.has('timeout'), true);
eq(JSON.parse(fs.readFileSync('/etc/demo.json', 'utf8')).timeout, 5, 'persisted');
fs.writeFileSync('/etc/demo.json', '{"timeout": 7}');
eq(cfg.get('timeout'), 7, 'edits by hand count');
fs.writeFileSync('/etc/demo.json', '{"timeout": "soon"}');
eq(cfg.get('timeout'), 2, 'an invalid stored value falls back to the default');
fs.writeFileSync('/etc/demo.json', 'not json');
eq(cfg.get('timeout'), 2, 'a broken file is ignored');
cfg.set('timeout', 9);
cfg.unset('timeout');
eq(cfg.get('timeout'), 2);
eq(fs.existsSync('/etc/demo.json'), false, 'the file of an empty configuration goes away');

// copies, not references
let tags: string[] = cfg.get('tags');
tags.push('b');
eq(cfg.get('tags').length, 1);

// validation
throwsCode(() => cfg.set('timeout', 'x'), 'ERR_CONFIG_INVALID', 'type');
throwsCode(() => cfg.set('timeout', 61), 'ERR_CONFIG_INVALID', 'max');
throwsCode(() => cfg.set('timeout', NaN), 'ERR_CONFIG_INVALID', 'finite');
throwsCode(() => cfg.set('count', 1.5), 'ERR_CONFIG_INVALID', 'integer');
throwsCode(() => cfg.set('name', 'z'), 'ERR_CONFIG_INVALID', 'enum');
throwsCode(() => cfg.set('verbose', 1), 'ERR_CONFIG_INVALID', 'boolean');
throwsCode(() => cfg.set('tags', ['a', 1]), 'ERR_CONFIG_INVALID', 'items');
throwsCode(() => cfg.set('map', { a: 'b' }), 'ERR_CONFIG_INVALID', 'values');
throwsCode(() => cfg.set('odd', 2), 'ERR_CONFIG_INVALID', 'validate');
throwsCode(() => cfg.get('nope'), 'ERR_CONFIG_UNKNOWN', 'unknown key');
throwsCode(() => config.get('nothing.x'), 'ERR_CONFIG_UNKNOWN', 'unknown name');
throwsCode(() => config.define('bad', { k: { type: 'number', default: 'x' } }), 'ERR_CONFIG_INVALID', 'invalid default');
throwsCode(() => config.define('bad name', {}), 'ERR_CONFIG_INVALID', 'name');
eq(fs.existsSync('/etc/demo.json'), false, 'nothing was stored by the failures');

// parse
eq(config.parse('demo.timeout', '4.5'), 4.5);
eq(config.parse('demo.verbose', 'yes'), true);
eq(config.parse('demo.verbose', 'off'), false);
eq(config.parse('demo.name', 'y'), 'y');
eq((config.parse('demo.tags', '["q"]') as string[])[0], 'q');
throwsCode(() => config.parse('demo.timeout', 'abc'), 'ERR_CONFIG_INVALID', 'parse number');
throwsCode(() => config.parse('demo.tags', '[q'), 'ERR_CONFIG_INVALID', 'parse json');

// list
let entry = config.list('demo.time')[0]!;
eq(entry.path, 'demo.timeout');
eq(entry.isSet, false);
eq(entry.description, 'Seconds to wait.');

// change events: the listener of this program hears a change made by another program, and unsets/no-ops
let seen: string[] = [];
cfg.on('change', (c) => { seen.push(`${c.path}:${c.oldValue}>${c.value}`); });
let all: string[] = [];
config.on('change', (c) => { all.push(c.path); });
cfg.set('timeout', 3);
cfg.set('timeout', 3);
cfg.unset('timeout');
cfg.unset('timeout');
eq(seen.join(), 'demo.timeout:2>3,demo.timeout:3>2', 'own changes, only real ones');
function program(...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/os/bin/config', args, { stdio: 'pipe', cwd: '/' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}
eq(program('set', 'demo.timeout', '8').status, 0);
eq(seen.length, 3, 'a change made by another program');
eq(seen[2], 'demo.timeout:2>8');
eq(all.join(), 'demo.timeout,demo.timeout,demo.timeout');

// the program
eq(program('get', 'demo.timeout').out, '8\n');
eq(program('set', 'demo.name', 'y').status, 0);
eq(program('get', 'demo.name').out, 'y\n', 'strings are printed as they are');
eq(program('set', 'demo.tags', '["q","r"]').status, 0);
eq(program('get', 'demo.tags').out, '["q","r"]\n');
let listed = program('list', 'demo.t').out;
eq(listed, 'demo.timeout = 8\ndemo.tags = ["q","r"]\n', 'schema order');
eq(program('list', 'demo.c').out, 'demo.count = 3 (default)\n');
assert(program().out.indexOf('demo.verbose = false (default)\n') >= 0, 'no arguments lists everything');
eq(program('unset', 'demo.timeout').status, 0);
eq(program('get', 'demo.timeout').out, '2\n');
let bad = program('set', 'demo.timeout', '99');
eq(bad.status, 1);
eq(bad.err, 'config: demo.timeout: must be at most 60\n');
bad = program('set', 'demo.timeout', 'abc');
eq(bad.status, 1);
eq(bad.err, 'config: demo.timeout: expected a number, got "abc"\n');
bad = program('get', 'demo.nope');
eq(bad.status, 1);
eq(bad.err, 'config: demo.nope: unknown key\n');
eq(program('list', 'zzz').err, "config: no key starts with 'zzz'\n");
let usage = program('frobnicate');
eq(usage.status, 2);
assert(usage.err.indexOf("config: unknown command 'frobnicate'\nUsage: config") === 0, 'usage error: ' + usage.err);
eq(program('get').status, 2);
eq(program('set', 'demo.timeout').status, 2);
let help = program('--help');
eq(help.status, 0);
assert(help.out.indexOf('Usage: config') === 0, 'help');
eq(program('set', 'demo.timeout', '1').status, 0);
eq(fs.existsSync('/etc/demo.json'), true);
program('unset', 'demo.timeout');
program('unset', 'demo.name');
program('unset', 'demo.tags');

// the keys the ROM defines itself (the program loads their modules)
let rom = config.list();
let paths = rom.map((e) => e.path);
for (let key of ['bash.aliases', 'bash.autocompleteHidden', 'edit.tabSize']) {
    assert(paths.indexOf(key) >= 0, 'ROM key ' + key);
}
eq(config.get('bash.aliases').dir, 'ls');
eq(config.get('edit.tabSize'), 4);
eq(program('set', 'edit.tabSize', '0').status, 1);
eq(program('set', 'bash.aliases', '{"ll":"ls"}').status, 0);
eq(config.get('bash.aliases').ll, 'ls');
program('unset', 'bash.aliases');
eq(fs.existsSync('/etc/bash.json'), false);
