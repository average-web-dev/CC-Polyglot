// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The config module (typed, validated values persisted in /etc/<name>.json, change events) and the config program,
// and the keys the ROM defines itself. Run by StdioLibraryTest.

import * as prelude from './prelude';
import config from 'config';
import fs from 'fs';
import system from 'system';
import { spawn, spawnSync } from 'child_process';

const eq = prelude.eq;

// The programs need `env` (bash) from /rom/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

function throwsCode(fn: () => void, code: string, message: string): void {
    try { fn(); } catch (error: any) { eq(error.code, code, message + ': code'); return; }
    assert(false, message + ': did not throw');
}

const demoSchema = {
    timeout: { type: 'number', default: 2, min: 0, max: 60, description: 'Seconds to wait.' },
    label: { type: 'string', default: '' },
    count: { type: 'number', default: 3, integer: true },
    name: { type: 'string', default: 'x', enum: ['x', 'y'] },
    verbose: { type: 'boolean', default: false },
    tags: { type: 'array', items: 'string', default: ['a'] },
    map: { type: 'object', values: 'number', default: {} },
    odd: { type: 'any', default: 1, validate: (v: unknown) => (typeof v === 'number' && v % 2 === 1 ? undefined : 'must be odd') },
} as const;
const cfg = config.define('demo', demoSchema);
// For the calls the types would rule out.
const loose = cfg as unknown as Config;
eq(config.define('demo', demoSchema), cfg, 'the same schema again gives the same handle');
throwsCode(() => config.define('demo', { timeout: { type: 'number', default: 1 } }), 'ERR_CONFIG_INVALID', 'another schema');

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
fs.rmSync('/etc/demo.json');
cfg.set('timeout', 9);
cfg.unset('timeout');
eq(cfg.get('timeout'), 2);
eq(fs.existsSync('/etc/demo.json'), false, 'the file of an empty configuration goes away');

// copies, not references
let tags: string[] = cfg.get('tags');
tags.push('b');
eq(cfg.get('tags').length, 1);

// validation
throwsCode(() => loose.set('timeout', 'x'), 'ERR_CONFIG_INVALID', 'type');
throwsCode(() => loose.set('timeout', 61), 'ERR_CONFIG_INVALID', 'max');
throwsCode(() => loose.set('timeout', NaN), 'ERR_CONFIG_INVALID', 'finite');
throwsCode(() => loose.set('count', 1.5), 'ERR_CONFIG_INVALID', 'integer');
throwsCode(() => loose.set('name', 'z'), 'ERR_CONFIG_INVALID', 'enum');
throwsCode(() => loose.set('verbose', 1), 'ERR_CONFIG_INVALID', 'boolean');
throwsCode(() => loose.set('tags', ['a', 1]), 'ERR_CONFIG_INVALID', 'items');
throwsCode(() => loose.set('map', { a: 'b' }), 'ERR_CONFIG_INVALID', 'values');
throwsCode(() => loose.set('odd', 2), 'ERR_CONFIG_INVALID', 'validate');
throwsCode(() => loose.get('nope'), 'ERR_CONFIG_UNKNOWN', 'unknown key');
throwsCode(() => config.get('nothing.x'), 'ERR_CONFIG_UNKNOWN', 'unknown name');
throwsCode(() => config.define('bad', { k: { type: 'number', default: 'x' } } as const), 'ERR_CONFIG_INVALID', 'invalid default');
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

// change events: listeners run on a later turn of their thread, only for real changes
let seen: string[] = [];
cfg.on('change', (c) => { seen.push(`${c.path}:${c.oldValue}>${c.value}`); });
let all: string[] = [];
config.on('change', (c) => { all.push(c.path); });
cfg.set('timeout', 3);
cfg.set('timeout', 3);
cfg.unset('timeout');
cfg.unset('timeout');
eq(seen.length, 0, 'not called while the setter runs');
await prelude.sleep(1);
eq(seen.join(), 'demo.timeout:2>3,demo.timeout:3>2', 'own changes, only real ones');
function succeeds(result: { status: number | null; err: string }): void {
    eq(result.status, 0, result.err);
}

function program(...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/os/bin/config', args, { stdio: 'pipe', cwd: '/' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}
succeeds(program('set', 'demo.timeout', '8'));
await prelude.sleep(1);
eq(seen.length, 3, 'a change made by another program');
eq(seen[2], 'demo.timeout:2>8');
eq(all.join(), 'demo.timeout,demo.timeout,demo.timeout');

// the program
eq(program('get', 'demo.timeout').out, '8\n');
succeeds(program('set', 'demo.name', 'y'));
eq(program('get', 'demo.name').out, 'y\n', 'strings are printed as they are');
succeeds(program('set', 'demo.tags', '["q","r"]'));
eq(program('get', 'demo.tags').out, '["q","r"]\n');
let listed = program('list', 'demo.t').out;
eq(listed, 'demo.timeout = 8\ndemo.tags = ["q","r"]\n', 'schema order');
// Defaults need the schema: on GraalJS the program's process has none for demo (decided in 18.7a).
if ((requireInternal('internal/kernel') as { engine(): string }).engine() === 'rhino') {
    eq(program('list', 'demo.c').out, 'demo.count = 3 (default)\n');
    assert(program().out.indexOf('demo.verbose = false (default)\n') >= 0, 'no arguments lists everything');
}
eq(program('set', 'demo.label', '--', '-h').status, 0, '-- ends the options');
eq(program('get', 'demo.label').out, '-h\n');
program('unset', 'demo.label');
succeeds(program('unset', 'demo.timeout'));
// Defaults and checks need the schema too.
if ((requireInternal('internal/kernel') as { engine(): string }).engine() === 'rhino') {
    eq(program('get', 'demo.timeout').out, '2\n');
    let invalid = program('set', 'demo.timeout', '99');
    eq(invalid.status, 1);
    eq(invalid.err, 'config: demo.timeout: must be at most 60\n');
    invalid = program('set', 'demo.timeout', 'abc');
    eq(invalid.status, 1);
    eq(invalid.err, 'config: demo.timeout: expected a number, got "abc"\n');
}
let bad = program('get', 'demo.nope');
eq(bad.status, 1);
eq(bad.err, 'config: demo.nope: unknown key\n');
eq(program('list', 'zzz').err, "config: no key starts with 'zzz'\n");
let usage = program('frobnicate');
eq(usage.status, 2);
assert(usage.err.indexOf("config: unknown command 'frobnicate'\nUsage: config") === 0, 'usage error: ' + usage.err);
eq(program('get').status, 2);
eq(program('set', 'demo.timeout').status, 2);
let help = program('--help');
succeeds(help);
assert(help.out.indexOf('Usage: config') === 0, 'help');
succeeds(program('set', 'demo.timeout', '1'));
eq(fs.existsSync('/etc/demo.json'), true);
program('unset', 'demo.timeout');
program('unset', 'demo.name');
program('unset', 'demo.tags');

// the keys the ROM defines itself (the program loads their modules; on Rhino they land in the shared realm, on
// GraalJS only in the program's process)
const SHARED_SCHEMAS = (requireInternal('internal/kernel') as { engine(): string }).engine() === 'rhino';
if (SHARED_SCHEMAS) {
    let paths = config.list().map((e) => e.path);
    for (let key of ['bash.aliases', 'bash.autocompleteHidden', 'bash.historySize', 'bash.historyFileSize', 'edit.tabSize']) {
        assert(paths.indexOf(key) >= 0, 'ROM key ' + key);
    }
    eq(config.get('bash.aliases').dir, 'ls');
    eq(config.get('edit.tabSize'), 4);
}
assert(program('list', 'bash.').out.indexOf('bash.aliases = ') >= 0, 'the program knows the ROM keys');
eq(program('get', 'edit.tabSize').out, '4\n');
eq(program('get', 'bash.historySize').out, '500\n');
eq(program('set', 'bash.historyFileSize', '-1').status, 1);
eq(program('set', 'bash.historySize', '1.5').status, 1);
eq(program('set', 'edit.tabSize', '0').status, 1);
succeeds(program('set', 'bash.aliases', '{"ll":"ls"}'));
eq((SHARED_SCHEMAS ? config.get('bash.aliases') : config.rawGet('bash.aliases') as { ll?: string }).ll, 'ls');
program('unset', 'bash.aliases');
eq(fs.existsSync('/etc/bash.json'), false);


// ── review fixes ───────────────────────────────────────────────────────────────────────────────────────────────────

// A hand-broken file is neither lost nor overwritten
fs.writeFileSync('/etc/demo.json', '{"timeout": 5, "count": 7,}');
eq(cfg.get('timeout'), 2, 'reading falls back to the defaults');
for (let attempt of [() => cfg.set('timeout', 4), () => cfg.unset('count'), () => config.rawSet('demo.x', 1)]) {
    try { attempt(); assert(false, 'did not throw'); } catch (error: any) {
        eq(error.code, 'ERR_CONFIG_INVALID');
        eq(error.message, '/etc/demo.json: invalid JSON');
    }
}
eq(fs.readFileSync('/etc/demo.json', 'utf8'), '{"timeout": 5, "count": 7,}', 'the file is untouched');
eq(program('set', 'demo.timeout', '4').err, 'config: /etc/demo.json: invalid JSON\n');
fs.rmSync('/etc/demo.json');

// Writes go through a temporary file that is gone afterwards
cfg.set('count', 4);
cfg.set('count', 5);
eq(fs.existsSync('/etc/.demo.json.tmp'), false);
eq(JSON.parse(fs.readFileSync('/etc/demo.json', 'utf8')).count, 5);
cfg.unset('count');

// off() removes only what its owner added; once listeners can be removed
const second = config.define('demo2', { n: { type: 'number', default: 0 } } as const);
let log: string[] = [];
let record = (c: ConfigChange) => { log.push(c.path); };
cfg.on('change', record);
second.on('change', record);
cfg.off('change', record);
cfg.set('count', 6);
second.set('n', 1);
await prelude.sleep(1);
eq(log.join(), 'demo2.n', 'the listener of the other configuration stays');
cfg.unset('count');
second.unset('n');
second.off('change', record);
let onceCalls = 0;
let counter = () => { onceCalls++; };
cfg.once('change', counter);
cfg.set('count', 6);
cfg.set('count', 7);
await prelude.sleep(1);
eq(onceCalls, 1, 'once');
cfg.once('change', counter);
cfg.off('change', counter);
cfg.set('count', 8);
await prelude.sleep(1);
eq(onceCalls, 1, 'a once listener removed by off');
cfg.unset('count');
await prelude.sleep(1);

// Listeners of other jobs: they may block, a failing one does not break the setter, and they go with their job
fs.mkdirSync('/work/progs', { recursive: true });
fs.writeFileSync('/work/progs/foreign.js', `
    var config = require('config'), system = require('system'), fs = require('fs');
    exports.main = function () {
        config.on('change', function (c) { system.sleep(1); fs.appendFileSync('/work/heard.txt', c.path + '=' + c.value + '\\n'); });
        setInterval(function () {}, 1000);
    };`);
fs.writeFileSync('/work/progs/thrower.js', `
    exports.main = function () {
        require('config').on('change', function () { throw new Error('boom'); });
        setInterval(function () {}, 1000);
    };`);
fs.writeFileSync('/work/progs/ended.js', `
    exports.main = function () {
        require('config').on('change', function (c) { require('fs').appendFileSync('/work/ended.txt', c.path); });
    };`);
let foreign = spawn('/work/progs/foreign.js');
let thrower = spawn('/work/progs/thrower.js');
let ended = spawnSync('/work/progs/ended.js', [], { stdio: 'pipe' });
eq(ended.status, 0, String(ended.stderr));
await prelude.sleep(5);
cfg.set('timeout', 12);
await prelude.sleep(10);
eq(fs.readFileSync('/work/heard.txt', 'utf8'), 'demo.timeout=12\n', 'a blocking listener in a foreign job');
eq(fs.existsSync('/work/ended.txt'), false, 'listeners go with their job');
eq(cfg.get('timeout'), 12, 'the setter was not affected by the failing listener');
foreign.kill();
thrower.kill();
await prelude.sleep(2);
cfg.unset('timeout');

// Names, keys and options
throwsCode(() => new config.Config('../x', {}), 'ERR_CONFIG_INVALID', 'constructor checks the name');
throwsCode(() => new config.Config('x', { k: { type: 'nope', default: 1 } } as any), 'ERR_CONFIG_INVALID', 'constructor checks the schema');
throwsCode(() => config.define('proto', JSON.parse('{"__proto__": {"type": "number", "default": 1}}')), 'ERR_CONFIG_INVALID', '__proto__');
throwsCode(() => config.option('demo.toString'), 'ERR_CONFIG_UNKNOWN', 'inherited names are no keys');
throwsCode(() => config.get('demo.constructor'), 'ERR_CONFIG_UNKNOWN', 'inherited names are no keys');
try { (cfg.schema.timeout as any).max = 1e9; } catch { /* frozen */ }
throwsCode(() => loose.set('timeout', 61), 'ERR_CONFIG_INVALID', 'the schema is frozen');
throwsCode(() => loose.set('odd', undefined), 'ERR_CONFIG_INVALID', 'undefined');
throwsCode(() => config.define('undef', { k: { type: 'any', default: undefined } } as any), 'ERR_CONFIG_INVALID', 'undefined default');

// Keys of a program that has not defined them yet
let later = program('set', 'later.x', '5');
succeeds(later);
eq(later.err, 'config: later.x: not defined in this boot, stored without validation\n');
eq(program('get', 'later.x').out, '5\n');
eq(program('get', 'later.y').err, 'config: later.y: unknown key\n');
const laterCfg = config.define('later', { x: { type: 'number', default: 1 } } as const);
eq(laterCfg.get('x'), 5, 'checked once defined');
succeeds(program('unset', 'later.x'));
eq(fs.existsSync('/etc/later.json'), false);

// bash: aliases only in the interactive shell
let setAlias = program('set', 'bash.aliases', '{"say":"echo"}');
eq(setAlias.status, 0, setAlias.err);
let viaC = spawnSync('/rom/bin/bash', ['-c', 'say hi'], { stdio: 'pipe' });
assert(viaC.stderr.indexOf('bash: say: command not found') >= 0, 'bash -c does not expand aliases: ' + viaC.stderr);
program('unset', 'bash.aliases');

// The shell survives an unreadable configuration file: defaults and one warning
fs.mkdirSync('/etc/bash.json');
let warned = spawnSync('/rom/bin/bash', ['-c', 'echo ok'], { stdio: 'pipe' });
eq(warned.stdout, 'ok\n');
fs.rmSync('/etc/bash.json', { recursive: true });
