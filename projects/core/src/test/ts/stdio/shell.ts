// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The shell without a terminal (M7, #72 / #59 / #79): the parser, expansion, `bash -c` / scripts, background
// subshells, pipelines with builtins, and the command metadata of every ROM program. Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

// bash needs `env` and `util` from /rom/lang/js/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

const syntax = require('/rom/lang/js/lib/internal/shell/syntax') as any;
const metadata = require('/rom/lang/js/lib/internal/shell/metadata') as any;

fs.mkdirSync('/work', { recursive: true });
fs.writeFileSync('/work/a.txt', 'a');
fs.writeFileSync('/work/b.txt', 'b');
fs.writeFileSync('/work/argv.js', 'console.log(JSON.stringify(process.argv.slice(2)));\n');

/** `bash -c line args…` in /work: its status and output. */
function bash(line: string, ...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/bin/bash', ['-c', line, ...args], { stdio: 'pipe', cwd: '/work' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// ── Aliases holding operators (finding 3) ──────────────────────────────────────────────────────────────────────────
let items = syntax.parse('lg txt', { lg: 'ls | grep' });
eq(items.length, 1);
eq(items[0].command.first.commands.length, 2, 'an alias with | is a pipeline');
eq(syntax.unquote(items[0].command.first.commands[1].words[0]), 'grep');
eq(syntax.unquote(items[0].command.first.commands[1].words[1]), 'txt');
items = syntax.parse('both', { both: 'a && b; c' });
eq(items.length, 2);
eq(items[0].command.rest.length, 1);
// An alias is not expanded again from its own text, but others are (bash).
items = syntax.parse('ls', { ls: 'ls -a' });
eq(items[0].command.first.commands[0].words.map(syntax.unquote).join(' '), 'ls -a');
items = syntax.parse('ll', { ll: 'ls -l', ls: 'ls -a' });
eq(items[0].command.first.commands[0].words.map(syntax.unquote).join(' '), 'ls -a -l');

// quote(): a leading ~ or NAME= must not expand.
eq(syntax.quote('~x'), '\\~x');
eq(syntax.quote('A=1'), '\\A=1');
eq(syntax.quote('a b'), 'a\\ b');

// Script lines: `\` continues a line, an open quote continues it with the newline.
eq(JSON.stringify(syntax.commandLines('echo a \\\nb\necho "x\ny"\nlast')), JSON.stringify(['echo a b', 'echo "x\ny"', 'last']));

// ── Expansion ──────────────────────────────────────────────────────────────────────────────────────────────────────
// "$@": one field per positional parameter (finding 6).
let argv = bash('/work/argv.js "$@"', 'zero', 'a b', 'c');
eq(argv.out, '["a b","c"]\n', argv.err);
eq(bash('/work/argv.js "x$@y"', 'zero', '1', '2').out, '["x1","2y"]\n');
eq(bash('/work/argv.js "$@"', 'zero').out, '[]\n');
eq(bash('/work/argv.js $0 "$*"', 'zero', 'a', 'b').out, '["zero","a b"]\n');
// Assignments are neither split nor globbed; ~ after = expands.
eq(bash('X=*.txt; echo "$X"').out, '*.txt\n');
let tilde = bash('X=~; echo $X ~').out.trim().split(' ');
eq(tilde[0], tilde[1], '~ after = expands');

// ── Pipelines whose reader does not read (finding 4): the writer gets SIGPIPE instead of blocking ──────────────────
fs.writeFileSync('/work/big.txt', 'x'.repeat(200 * 1024));
let piped = bash('cat big.txt | true; echo after $?');
eq(piped.out, 'after 0\n');
piped = bash('cat big.txt | nosuchprogram; echo after');
eq(piped.out, 'after\n');
eq(piped.err, 'bash: nosuchprogram: command not found\n');

// ── kill %n in a script kills the job, not the script (finding 5) ──────────────────────────────────────────────────
let killed = bash('sleep 100 & kill %1; wait; echo next $?');
eq(killed.out, 'next 143\n');

// ── Options after a script's name are its own (finding 7) ──────────────────────────────────────────────────────────
fs.writeFileSync('/work/s.sh', 'echo "$0" "$@"\n');
let script = spawnSync('/rom/lang/js/bin/bash', ['s.sh', '-v', '--flag'], { stdio: 'pipe', cwd: '/work' });
eq(script.stdout, 's.sh -v --flag\n');
eq(bash('source s.sh --flag x').out, 'bash --flag x\n');
eq(bash('. s.sh -n').out, 'bash -n\n');
let monitor = (require('/rom/lang/js/os/bin/monitor') as any).command.tryParse(['right', 'ls', '-l', '--all']);
eq(monitor.ok, true);
eq(JSON.stringify(monitor.args.positionals.args), '["-l","--all"]');

// ── help <name> writes where the builtin's output goes (finding 8) ────────────────────────────────────────────────
eq(bash('help ls > help.txt; echo $?').out, '0\n');
eq((fs.readFileSync('/work/help.txt', 'utf8') as string).split('\n')[0], 'Usage: ls [options] [path...]');
eq(bash('help cd | grep -c Usage').out, '1\n');

// ── Background subshells keep the aliases and the positional parameters (finding 2) ───────────────────────────────
// `dir` is a default alias (bash.aliases); the subshell gets the line's $0 and $1 too.
eq(bash('dir /work > /work/bg.txt && echo "ok $0 $1" >> /work/bg.txt & wait; echo $?', 'zero', 'p1').out, '0\n');
let background = fs.readFileSync('/work/bg.txt', 'utf8') as string;
assert(background.includes('a.txt\n'), background);
assert(background.endsWith('ok zero p1\n'), background);

// ── Small things ───────────────────────────────────────────────────────────────────────────────────────────────────
eq(bash('exit -1').status, 255, 'a negative number is a positional');
eq(bash('OLDPWD=/nope; cd -').out, '', 'cd - prints nothing before it fails');
fs.mkdirSync('/work/tree/sub', { recursive: true });
eq(spawnSync('/rom/lang/js/os/bin/cp', ['-R', 'tree', 'tree2'], { stdio: 'pipe', cwd: '/work' }).status, 0);
eq(fs.existsSync('/work/tree2/sub'), true);
eq(spawnSync('/rom/lang/js/os/bin/rm', ['-Rf', 'tree2'], { stdio: 'pipe', cwd: '/work' }).status, 0);
eq(fs.existsSync('/work/tree2'), false);
eq(spawnSync('/rom/lang/js/os/bin/rm', ['-f'], { stdio: 'pipe' }).status, 0, 'rm -f without operands');
eq(spawnSync('/rom/lang/js/os/bin/rm', [], { stdio: 'pipe' }).status, 2);
eq(bash('echo hi | grep h - a.txt').out, '(standard input):hi\n');

// ── Every ROM program has command metadata with --help and completion (#79) ────────────────────────────────────────
let manifest = metadata.manifestEntries();
let checked = 0;
for (let dir of ['/rom/lang/js/os/bin', '/rom/lang/js/os/sbin', '/rom/lang/js/bin', '/rom/lang/js/bin/turtle', '/rom/lang/js/bin/command', '/rom/lang/js/games']) {
    for (let entry of fs.readdirSync(dir)) {
        let path = `${dir}/${entry}`;
        if (!entry.endsWith('.js') || fs.statSync(path).isDirectory()) continue;
        let command = metadata.commandAt(path);
        assert(command !== undefined, `${path} has no command metadata`);
        assert(command.complete([], '--').indexOf('--help') >= 0, `${path}: --help is not completed`);
        assert(manifest[path.replace(/\.js$/, '')] !== undefined || manifest[path] !== undefined, `${path} is not in the manifest`);
        checked++;
    }
}
assert(checked > 40, `only ${checked} programs`);
