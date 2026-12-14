// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// util aligned with Node (17.27a), util.parseArgs and util.defineCommand (17.27, #79).

import * as prelude from './prelude';
import util from 'util';
import { defineCommand, parseArgs, types, MIMEType } from 'util';

const eq = prelude.eq, throws = prelude.throws, matches = prelude.matches;
const json = (value: unknown) => JSON.stringify(value);

// ── util.types ──
eq(types.isPromise(Promise.resolve()), true);
eq(types.isPromise({ then() {} }), false);
eq(types.isDate(new Date()), true);
eq(types.isRegExp(/x/), true);
eq(types.isMap(new Map()), true);
eq(types.isSet(new Set()), true);
eq(types.isUint8Array(new Uint8Array(1)), true);
eq(types.isUint8Array(new Int8Array(1)), false);
eq(types.isTypedArray(new Float64Array(1)), true);
eq(types.isTypedArray(new DataView(new ArrayBuffer(1))), false);
eq(types.isArrayBufferView(new DataView(new ArrayBuffer(1))), true);
eq(types.isAnyArrayBuffer(new ArrayBuffer(1)), true);
eq(types.isNativeError(new TypeError('x')), true);
eq(types.isBoxedPrimitive(Object(1)), true);
eq(types.isBoxedPrimitive(1), false);
eq(types.isNumberObject(Object(1)), true);
eq(types.isStringObject(Object('s')), true);
eq(types.isGeneratorFunction(function* () { /* empty */ }), true);
eq(types.isGeneratorFunction(function () { /* empty */ }), false);
eq(util.types, types, 'util.types is the same object');

// ── callbackify / deprecate / debuglog / parseEnv / aborted ──
let results: string[] = [];
util.callbackify(() => Promise.resolve(7))((err: unknown, value: unknown) => results.push(`ok ${err} ${value}`));
util.callbackify(() => Promise.reject(null))((err: any) => results.push(`falsy ${err.code} ${err.reason}`));

let warnings: string[] = [];
let realWrite = process.stderr.write;
(process.stderr as any).write = (text: string) => { warnings.push(text); return true; };
try {
    let old = util.deprecate((a: number) => a * 2, 'old() is deprecated', 'DEP_X');
    eq(old(2), 4);
    eq(old(3), 6);
    let old2 = util.deprecate(() => 1, 'other', 'DEP_X');
    old2();
    process.env.NODE_DEBUG = 'cmd*';
    let log = util.debuglog('cmdtest');
    eq(log.enabled, true);
    log('value %d', 5);
    eq(util.debuglog('other').enabled, false);
} finally {
    (process.stderr as any).write = realWrite;
    delete process.env.NODE_DEBUG;
}
eq(warnings[0], '[DEP_X] DeprecationWarning: old() is deprecated\n');
eq(warnings.length, 2, 'once per code: ' + json(warnings));
eq(warnings[1], `CMDTEST ${process.pid}: value 5\n`);

eq(json(util.parseEnv('A=1\n# comment\nexport B = "two\\nlines" # c\nC=\'x y\'\nD=\nE=e # tail\n')),
    json({ A: '1', B: 'two\nlines', C: 'x y', D: '', E: 'e' }));

let controller = new AbortController();
let abortedDone = false;
util.aborted(controller.signal, {}).then(() => { abortedDone = true; });
controller.abort();

// ── system errors, toUSVString, TextEncoder, MIMEType ──
eq(util.getSystemErrorName(-2), 'ENOENT');
eq(util.getSystemErrorMessage(-13), 'permission denied');
eq(util.getSystemErrorMap().get(-17)![0], 'EEXIST');
eq(util.getSystemErrorName(-9999), 'Unknown system error -9999');
throws(() => util.getSystemErrorName(2));
eq(util.toUSVString('a\ud800b'), 'a�b');
eq(util.toUSVString('😀'), '😀');
eq(util.TextEncoder, TextEncoder);
eq(util.TextDecoder, TextDecoder);

let mime = new MIMEType('Text/HTML; Charset="utf-8"; q=1;bad;=x');
eq(mime.essence, 'text/html');
eq(mime.params.get('charset'), 'utf-8');
eq(String(mime), 'text/html;charset=utf-8;q=1');
mime.params.set('name', 'a b');
eq(String(mime), 'text/html;charset=utf-8;q=1;name="a b"');
throws(() => new MIMEType('nope'), 'ERR_INVALID_MIME_SYNTAX');

// ── parseArgs (Node's examples) ──
{
    let { values, positionals } = parseArgs({
        args: ['-f', '--bar', 'b', 'pos'],
        options: { foo: { type: 'boolean', short: 'f' }, bar: { type: 'string' } },
        allowPositionals: true,
    });
    eq(json(values), json({ foo: true, bar: 'b' }));
    eq(json(positionals), json(['pos']));
}
{
    let { values } = parseArgs({
        args: ['-abfval', '-n', '1', '-n', '2', '--', '-x'],
        options: { a: { type: 'boolean' , short: 'a' }, b: { type: 'boolean', short: 'b' }, f: { type: 'string', short: 'f' },
            n: { type: 'string', short: 'n', multiple: true }, d: { type: 'string', default: 'dv' } },
        allowPositionals: true,
    });
    eq(json(values), json({ a: true, b: true, f: 'val', n: ['1', '2'], d: 'dv' }));
}
throws(() => parseArgs({ args: ['--nope'], options: {} }), 'ERR_PARSE_ARGS_UNKNOWN_OPTION');
throws(() => parseArgs({ args: ['x'], options: {} }), 'ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL');
throws(() => parseArgs({ args: ['--s'], options: { s: { type: 'string' } } }), 'ERR_PARSE_ARGS_INVALID_OPTION_VALUE');
throws(() => parseArgs({ args: ['--b=1'], options: { b: { type: 'boolean' } } }), 'ERR_PARSE_ARGS_INVALID_OPTION_VALUE');
eq(json(parseArgs({ args: ['--no-color'], options: { color: { type: 'boolean' } }, allowNegative: true }).values),
    json({ color: false }));
eq(json(parseArgs({ args: ['--x=1', '-y'], strict: false }).values), json({ x: '1', y: true }));
eq(json(parseArgs({ args: ['-f', 'v', '--', 'p'], options: { f: { type: 'string', short: 'f' } }, tokens: true,
    allowPositionals: true }).tokens), json([
    { kind: 'option', name: 'f', rawName: '-f', index: 0, value: 'v', inlineValue: false },
    { kind: 'option-terminator', index: 2 },
    { kind: 'positional', index: 3, value: 'p' },
]));

// ── defineCommand ──
const ls = defineCommand({
    name: 'ls',
    description: 'List files.',
    options: {
        all: { type: 'boolean', short: 'a', description: 'Show hidden files' },
        recursive: { type: 'boolean', short: 'r' },
        depth: { type: 'integer', description: 'How deep', validate: (n: number) => n >= 0 || 'must not be negative' },
        sort: { choices: ['name', 'size'] as const, default: 'name', description: 'Order' },
        ignore: { type: 'string', multiple: true, short: 'I' },
    },
    positionals: [{ name: 'path', description: 'Where', complete: 'directory' }],
    examples: ['ls -a /rom'],
});

function args<D>(outcome: CommandParseOutcome<D>): Args<D> {
    if (!outcome.ok) throw new Error('error' in outcome ? outcome.error.message : 'help');
    return outcome.args;
}

{
    let a = args(ls.tryParse(['-ar', '--depth', '3', '/rom', '-I', 'x', '--ignore=y']));
    // Typed from the definition (these would not compile otherwise).
    let all: boolean = a.get('all');
    let depth: number | undefined = a.get('depth');
    let sort: 'name' | 'size' = a.get('sort');
    let ignore: string[] = a.get('ignore');
    let path: string | undefined = a.positionals.path;
    eq(json([all, a.get('recursive'), depth, sort, ignore, path]), json([true, true, 3, 'name', ['x', 'y'], '/rom']));
    eq(a.has('all'), true);
    eq(a.has('sort'), false);
    eq(a.get('help'), false);
}
{
    let a = args(ls.tryParse([]));
    eq(json([a.get('all'), a.get('depth'), a.get('ignore'), a.positionals.path]), json([false, undefined, [], undefined]));
    eq(json(args(ls.tryParse(['--', '-a'])).positionals), json({ path: '-a' }));
}
function usageError(argv: string[]): string {
    let outcome = ls.tryParse(argv);
    if (outcome.ok || !('error' in outcome)) throw new Error('expected a usage error for ' + json(argv));
    eq(outcome.error.code, 'ERR_USAGE');
    return outcome.error.message;
}
eq(usageError(['--nope']), "unknown option '--nope'");
eq(usageError(['-z']), "unknown option '-z'");
eq(usageError(['--depth']), "option '--depth' needs a value");
eq(usageError(['--depth', 'x']), "option '--depth': 'x' is not a number");
eq(usageError(['--depth=1.5']), "option '--depth': '1.5' is not an integer");
eq(usageError(['--depth=-1']), "option '--depth': must not be negative");
eq(usageError(['--sort', 'date']), "option '--sort': 'date' is not one of name, size");
eq(usageError(['--all=1']), "option '--all' does not take a value");
eq(usageError(['a', 'b']), "unexpected argument 'b'");

{
    let help = ls.tryParse(['-a', '--help']);
    assert(!help.ok && 'help' in help, 'help');
    matches((help as { help: string }).help, /^Usage: ls \[options\] \[path\]\n\nList files\.\n/);
    let text = ls.help('ls', 79);
    matches(text, /\n  -r, --recursive\n/, 'no trailing spaces');
    matches(text, /\n  -a, --all +Show hidden files\n/);
    matches(text, /\n      --depth <n> +How deep\n/);
    matches(text, /\n      --sort <name\|size> +Order \(default: name\)\n/);
    matches(text, /\n  -h, --help +Show this help and exit\n/);
    matches(text, /\nExamples:\n  ls -a \/rom$/);
}

// Positionals: required, variadic, typed.
const cp = defineCommand({
    name: 'cp',
    positionals: [
        { name: 'source', required: true },
        { name: 'more', variadic: true, required: true },
    ],
});
{
    let a = args(cp.tryParse(['a', 'b', 'c']));
    let source: string = a.positionals.source;
    eq(json([source, a.positionals.more]), json(['a', ['b', 'c']]));
    let missing = cp.tryParse(['a']);
    eq(!missing.ok && 'error' in missing ? missing.error.message : '', 'missing argument <more>');
    eq(cp.usage(), 'Usage: cp <source> <more>...');
}

// Subcommands, nested.
const tool = defineCommand({
    name: 'tool',
    options: { verbose: { type: 'boolean', short: 'v' } },
    subcommands: {
        start: defineCommand({ description: 'Start it', positionals: [{ name: 'unit', required: true,
            complete: () => ['alpha', 'beta', 'gamma'] }], options: { now: { type: 'boolean' } } }),
        net: defineCommand({ description: 'Network', subcommands: {
            up: defineCommand({ positionals: [{ name: 'count', type: 'integer' }] }),
        } }),
    },
});
{
    let a = args(tool.tryParse(['-v', 'start', '--now', 'beta']));
    eq(a.get('verbose'), true);
    let sub = a.subcommand;
    eq(sub?.name, 'start');
    if (sub?.name === 'start') {
        let unit: string = sub.args.positionals.unit;
        eq(unit, 'beta');
        eq(sub.args.get('now'), true);
    }
    let nested = args(tool.tryParse(['net', 'up', '4'])).subcommand;
    if (nested?.name === 'net') {
        let up = nested.args.subcommand;
        eq(up?.name, 'up');
        if (up?.name === 'up') eq(up.args.positionals.count, 4);
    } else {
        assert(false, 'net');
    }
    eq(args(tool.tryParse([])).subcommand, undefined);
    let unknown = tool.tryParse(['stop']);
    eq(!unknown.ok && 'error' in unknown ? unknown.error.message : '', "unknown command 'stop'");
    let subError = tool.tryParse(['start']);
    eq(!subError.ok && 'error' in subError ? `${subError.error.command}: ${subError.error.message}` : '',
        'tool start: missing argument <unit>');
    let subHelp = tool.tryParse(['start', '-h']);
    matches(!subHelp.ok && 'help' in subHelp ? subHelp.help : '', /^Usage: tool start \[options\] <unit>\n\nStart it/);
    let topHelp = tool.tryParse(['--help']);
    matches(!topHelp.ok && 'help' in topHelp ? topHelp.help : '', /\nCommands:\n  start +Start it\n  net +Network\n/);
}

// Completion.
eq(json(ls.complete([], '--d')), json(['--depth=']));
eq(json(ls.complete(['-a'], '-')), json(['--depth=', '--help', '--ignore=', '--recursive', '--sort=', '-I', '-h', '-r']));
eq(json(ls.complete(['--sort'], '')), json(['name', 'size']));
eq(json(ls.complete([], '--sort=s')), json(['--sort=size']));
eq(json(tool.complete([], '')), json(['net', 'start']));
eq(json(tool.complete(['-v', 'start'], 'g')), json(['gamma']));
eq(json(tool.complete(['net'], '')), json(['up']));
eq(json(tool.complete(['start', 'alpha'], '')), json([]));

throws(() => defineCommand({ options: { x: { type: 'float' as any } } }), 'ERR_INVALID_ARG_VALUE');
throws(() => defineCommand({ positionals: [{ name: 'a', variadic: true }, { name: 'b' }] }), 'ERR_INVALID_ARG_VALUE');

await new Promise((resolve) => setTimeout(resolve, 1));
eq(json(results), json(['ok null 7', 'falsy ERR_FALSY_VALUE_REJECTION null']));

// ── Completion of programs the shell cannot read (L3a): completion mode, completion files ──
{
    const fs = require('fs') as FsModule;
    const { spawn } = require('child_process') as typeof import('child_process');
    type Completion = { complete(words: string[], partial: string, ctx?: { cwd: string }): string[] | Promise<string[]> };
    const metadata = require('/rom/lib/internal/shell/metadata') as {
        COMPLETE_ENV: string;
        COMPLETIONS_DIR: string;
        COMPLETION_TIMEOUT_MS: number;
        completeByRunning(file: string, words: string[], partial: string, ctx: { cwd: string }): Promise<string[]>;
        completionAt(path: string): Completion | undefined;
        commandAt(path: string): { name: string } | undefined;
    };
    const ctx = { cwd: '/' };
    fs.mkdirSync('/completion', { recursive: true });
    fs.writeFileSync('/completion/greet.lua', [
        'local util = require("util")',
        'local command = util.defineCommand({ name = "greet",',
        '    options = { loud = { type = "boolean" }, color = { choices = { "red", "green" } } },',
        '    positionals = { { name = "who", complete = function() return { "alice", "bob" } end } } })',
        'local args = command:parse()',
        'print("hello " .. tostring(args.positionals.who))',
    ].join('\n'));
    fs.writeFileSync('/completion/plain.lua', 'print("no definition here")');
    fs.writeFileSync('/completion/slow.lua',
        '-- defineCommand comes later\nrequire("timers").setInterval(function() end, 1000)');

    // A Lua program completes itself in completion mode, its functions included.
    eq(json(await metadata.completeByRunning('/completion/greet.lua', ['--color'], 'g', ctx)), json(['green']));
    eq(json(await metadata.completeByRunning('/completion/greet.lua', ['--loud'], 'b', ctx)), json(['bob']));
    let running = metadata.completionAt('/completion/greet.lua')!;
    eq(json(await running.complete([], '--l', ctx)), json(['--loud']));
    // Only programs whose source mentions defineCommand run; one that takes too long has no candidates.
    eq(metadata.completionAt('/completion/plain.lua'), undefined);
    let started = Date.now();
    eq(json(await metadata.completeByRunning('/completion/slow.lua', [], '', ctx)), json([]));
    eq(Date.now() - started < metadata.COMPLETION_TIMEOUT_MS + 3000, true);

    // POLYGLOT_COMPLETE=definition: parse() prints the manifest entry (dynamic: it has a function).
    let child = spawn('/completion/greet.lua', [], {
        stdio: 'pipe', env: { ...process.env as Record<string, string>, [metadata.COMPLETE_ENV]: 'definition' },
    });
    let out = '';
    child.stdout!.on('data', (chunk: string) => { out += chunk; });
    let code = await new Promise<number | null>((resolve) => child.on('close', (status: number | null) => resolve(status)));
    eq(code, 0);
    let entry = JSON.parse(out);
    eq(entry.dynamic, true);
    eq(json(entry.definition.options.color.choices), json(['red', 'green']));
    eq(entry.definition.positionals[0].name, 'who');
    eq(entry.definition.positionals[0].complete, undefined);

    // A completions file is read instead of running the program; a dynamic one still runs it.
    fs.mkdirSync(metadata.COMPLETIONS_DIR, { recursive: true });
    fs.writeFileSync(`${metadata.COMPLETIONS_DIR}/greet.json`, out);
    eq(metadata.commandAt('/completion/greet.lua')!.name, 'greet');
    let dynamic = metadata.completionAt('/completion/greet.lua')!;
    eq(json(await dynamic.complete([], 'a', ctx)), json(['alice']));
    fs.rmSync(`${metadata.COMPLETIONS_DIR}/greet.json`);
    fs.writeFileSync(`${metadata.COMPLETIONS_DIR}/plain.json`,
        JSON.stringify({ definition: { options: { color: { choices: ['red', 'green'] } } } }));
    let fromFile = metadata.completionAt('/completion/plain.lua')!;
    eq(json(fromFile.complete(['--color'], '', ctx)), json(['green', 'red']));
    fs.rmSync(`${metadata.COMPLETIONS_DIR}/plain.json`);
}

eq(abortedDone, true);
