// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The small programs in /rom/lang/js/os/bin (#7), run as a shell would and checked by their output. Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import redstone from 'redstone';
import system from 'system';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

/** Run /rom/lang/js/os/bin/<name> with `args`: its exit code and what it wrote (stdout, then stderr). */
function run(name: string, ...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/os/bin/' + name, args, { stdio: 'pipe', cwd: '/work' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

/** Whether `text` matches `pattern`, with the text in the message. */
function matches(text: string, pattern: RegExp, message: string): void {
    eq(pattern.test(text), true, `${message}: ${JSON.stringify(text)}`);
}

fs.mkdirSync('/work/dir', { recursive: true });
fs.writeFileSync('/work/file.txt', 'x');

/** Run with `input` on stdin. */
function runWith(input: string, name: string, ...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/os/bin/' + name, args, { stdio: 'pipe', cwd: '/work', input });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// Every program has --help (exit code 0) and reports a wrong command line with exit code 2 (util.defineCommand).
let help = run('cp', '--help');
eq(help.status, 0);
eq(help.out.split('\n')[0], 'Usage: cp [options] <source>...');
let wrong = run('cp', '--nope');
eq(wrong.status, 2);
eq(wrong.err.split('\n')[0], "cp: unknown option '--nope'");

// echo: -n, -e; anything else is printed
eq(run('echo', 'a', 'b').out, 'a b\n');
eq(run('echo', '-n', 'a').out, 'a');
eq(run('echo', '-e', 'a\\tb\\c', 'x').out, 'a\tb');
eq(run('echo', '-x', '--help').out, '-x --help\n');

// cat, grep (stdin or files), sleep
fs.writeFileSync('/work/lines.txt', 'apple\nBanana\ncherry\n');
eq(run('cat', '-n', 'lines.txt').out, '     1  apple\n     2  Banana\n     3  cherry\n');
eq(runWith('x\ny\n', 'cat').out, 'x\ny\n');
eq(run('grep', 'an', 'lines.txt').out, 'Banana\n');
eq(run('grep', '-i', '-c', 'A', 'lines.txt').out, '2\n');
eq(run('grep', '-v', '-n', 'an', 'lines.txt').out, '1:apple\n3:cherry\n');
eq(runWith('one\ntwo\n', 'grep', 'tw').out, 'two\n');
eq(run('grep', 'zzz', 'lines.txt').status, 1, 'no match');
eq(run('grep', '(', 'lines.txt').status, 2, 'a bad pattern');
let slept = system.clock();
eq(run('sleep', '0.2').status, 0);
// The clock counts ticks in floating point: 0.2 s may read as 0.19999….
eq(system.clock() - slept >= 0.2 - 1e-9, true, 'sleep waits: ' + (system.clock() - slept));

// ls hides dot files unless -a; one name per line without a TTY
fs.writeFileSync('/work/.hidden', '');
eq(run('ls').out.split('\n').indexOf('.hidden'), -1);
eq(run('ls', '-a').out.split('\n').indexOf('.hidden') >= 0, true);
fs.rmSync('/work/.hidden');

// cp / mv into a directory
eq(run('cp', 'file.txt', 'lines.txt', 'dir').status, 0);
eq(fs.existsSync('/work/dir/file.txt') && fs.existsSync('/work/dir/lines.txt'), true);
eq(run('cp', 'dir', 'dir2').status, 1, 'a directory needs -r');
eq(run('cp', '-r', 'dir', 'dir2').status, 0);
eq(fs.existsSync('/work/dir2/lines.txt'), true);
eq(run('mv', 'dir2/file.txt', 'dir2/lines.txt', 'dir').status, 0);
eq(fs.readdirSync('/work/dir2').length, 0);
eq(run('mv', 'a', 'b', 'file.txt').status, 2, 'several sources need a directory');
eq(run('rm', '-r', 'dir2').status, 0);
eq(fs.existsSync('/work/dir2'), false);

// drive
eq(run('drive').out, 'hdd\n');
eq(run('drive', '/rom').out, 'rom\n');
eq(run('drive', 'nope').status, 1);

// id and label
system.setComputerLabel();
matches(run('id').out, /^This is computer #\d+\n$/, 'id');
eq(run('id', 'left').status, 1, 'no drive or computer on the left');
eq(run('label', 'get').out, 'Computer has no label\n');
eq(run('label', 'set', 'Mine').out, 'Computer label set to "Mine"\n');
eq(system.getComputerLabel(), 'Mine');
matches(run('id').out, /^This is computer #\d+ \(Mine\)\n$/, 'id with label');
eq(run('label', 'clear').out, 'Computer label cleared\n');
eq(system.getComputerLabel(), null, 'a @Nullable return is null, not undefined');
eq(run('label').status, 2, 'usage');
eq(run('label', 'get', 'left').err, 'label: left: No disk drive\n');

// monitor (no monitor attached in this test; the gametests have real ones)
eq(run('monitor').status, 2, 'usage');
eq(run('monitor', 'left', 'ls').err, 'monitor: left: No monitor\n');
eq(run('monitor', 'scale', 'left', '2').err, 'monitor: left: No monitor\n');

// mount (no drive attached here; moving a disk is a gametest)
eq(run('mount').out, 'No disks mounted\n');
eq(run('mount', 'left', '/floppy').err, 'mount: left: No disk drive\n');
eq(run('mount', 'left').status, 2, 'usage');

// time and about
matches(run('time').out, /^The time is \d{1,2}:\d\d [AP]M on Day \d+\n$/, 'time');
eq(run('about').out.split('\n')[0].indexOf(system.getHost()) >= 0, true, 'about names the host');

// programs: the programs on PATH in columns
process.env.PATH = '/rom/lang/js/os/bin';
let programs = run('programs').out;
matches(programs, /^about\ncat\nchat\nchvt\n/, 'one per line without a TTY');
eq(programs.indexOf('readline'), -1, 'no libraries');

// A bare name is looked up on PATH only: `redstone` is the program, although there is a native module of that name.
let byName = spawnSync('redstone', ['set', 'top', '3'], { stdio: 'pipe' });
eq(byName.status, 0, byName.stderr);
eq(redstone.getAnalogOutput('top'), 3);
eq(spawnSync('fs', [], { stdio: 'pipe' }).error?.message, 'spawn fs ENOENT', 'a module is no program');
eq(programs.split('\n').every((line) => line.length <= 51), true, 'fits the width');

// redstone
eq(run('redstone', 'set', 'top', '7').status, 0);
eq(redstone.getAnalogOutput('top'), 7);
run('redstone', 'set', 'top', 'off');
eq(redstone.getAnalogOutput('top'), 0);
run('redstone', 'set', 'back', 'red', 'on');
eq(redstone.getBundledOutput('back')[14], true, 'bundled red');
run('redstone', 'set', 'back', 'red', 'off');
eq(redstone.getBundledOutput('back')[14], false);
eq(run('redstone', 'set', 'top', '16').status, 1);
let side = run('redstone', 'set', 'up', '1');
eq(side.status, 2);
eq(side.err.split('\n')[0], "redstone: set: side: 'up' is not one of top, bottom, left, right, front, back");
eq(run('redstone', 'probe').out, 'No redstone inputs\n');
// pulse: on and off again, the program ends with the last pulse.
let start = system.clock();
eq(run('redstone', 'pulse', 'left', '2', '0.1').status, 0);
eq(redstone.getOutput('left'), false, 'off after pulsing');
eq(system.clock() - start >= 0.29, true, 'on, off, on, off 0.1 s apart (no wait after the last): ' + (system.clock() - start));
