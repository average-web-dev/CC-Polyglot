// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The Linux basics (M8, #73) without a terminal: what each program prints for files and for stdin, its exit codes and
// errors, and pipelines of them. Run by StdioLibraryTest.

import * as prelude from './prelude';
import fs from 'fs';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

// bash needs `env` and `util` from /rom/lang/js/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

fs.mkdirSync('/work', { recursive: true });
const file = (name: string, text: string) => fs.writeFileSync('/work/' + name, text);
const read = (name: string) => fs.readFileSync('/work/' + name, 'utf8') as string;

/** `bash -c line` in /work: its status and output. */
function bash(line: string): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/bin/bash', ['-c', line], { stdio: 'pipe', cwd: '/work' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

/** A command line that succeeds, prints `out` and nothing on stderr. */
function prints(line: string, out: string): void {
    let result = bash(line);
    eq(result.err, '', line);
    eq(result.out, out, line);
    eq(result.status, 0, line);
}

/** A command line that fails with `status` and `message` on stderr. */
function failsWith(line: string, status: number, message: string): void {
    let result = bash(line);
    eq(result.status, status, line);
    assert(result.err.includes(message), `${line}: ${result.err}`);
}

file('fruit', 'pear\napple\npear\nBanana\napple\npear\n');
file('numbers', '1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n11\n12\n');
file('open', 'a\nb');

// ── touch ──────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('touch new', '');
eq(read('new'), '');
let before = fs.statSync('/work/fruit').mtimeMs;
bash('sleep 0.1');
prints('touch fruit', '');
assert(fs.statSync('/work/fruit').mtimeMs > before, 'touch moves the modification time');
eq(read('fruit').split('\n').length, 7, 'touch keeps the contents');
prints('touch -c absent', '');
eq(fs.existsSync('/work/absent'), false);
failsWith('touch no/such/file', 1, 'touch: no/such/file: No such file or directory');
failsWith('touch', 2, 'touch: missing argument <file>');

// ── less / more off a terminal: as cat ─────────────────────────────────────────────────────────────────────────────
prints('less open', 'a\nb');
prints('cat open | less', 'a\nb');
prints('more fruit | wc -l', '6\n');
failsWith('less nope', 1, 'less: nope: No such file or directory');

// ── head ───────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('head numbers', '1\n2\n3\n4\n5\n6\n7\n8\n9\n10\n');
prints('head -n 2 numbers', '1\n2\n');
prints('head -3 numbers', '1\n2\n3\n');
prints('head -n -10 numbers', '1\n2\n');
prints('head -n 0 numbers', '');
prints('cat numbers | head -n 1', '1\n');
prints('head -c 3 fruit', 'pea');
prints('head -c -3 open', '');
prints('head -n 5 open', 'a\nb');
prints('head -n 1 open numbers', '==> open <==\na\n\n==> numbers <==\n1\n');
prints('head -q -n 1 - numbers < open', 'a\n1\n');
prints('ls /rom/lang/js/os/bin | head -n 2 | wc -l', '2\n');
failsWith('head -n x numbers', 2, "head: invalid number of lines: 'x'");
failsWith('head nope', 1, 'head: nope: No such file or directory');

// A writer ends when head has enough (SIGPIPE).
file('big', 'line\n'.repeat(40000));
prints('cat big | head -n 1', 'line\n');

// ── tail ───────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('tail -n 2 numbers', '11\n12\n');
prints('tail -2 numbers', '11\n12\n');
prints('tail -n +11 numbers', '11\n12\n');
prints('tail -n 0 numbers', '');
prints('tail -c 3 numbers', '12\n');
prints('tail -n 1 open', 'b');
prints('cat numbers | tail -n 1', '12\n');
prints('tail -n 1 open numbers', '==> open <==\nb\n==> numbers <==\n12\n');
failsWith('tail nope', 1, 'tail: nope: No such file or directory');
failsWith('tail -f nope', 1, 'tail: nope: No such file or directory');

// ── wc ─────────────────────────────────────────────────────────────────────────────────────────────────────────────
file('words', 'one two\nthree\n');
prints('wc words', ' 2  3 14 words\n');
prints('wc -l words', '2 words\n');
prints('cat words | wc -w', '3\n');
prints('wc < words', '      2       3      14\n');
prints('wc -l words open', '2 words\n1 open\n3 total\n');
file('umlaut', 'ä\n');
prints('wc -c umlaut', '3 umlaut\n');
prints('wc -m umlaut', '2 umlaut\n');
prints('wc -L words', '7 words\n');
failsWith('wc nope', 1, 'wc: nope: No such file or directory');

// ── sort ───────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('sort fruit', 'Banana\napple\napple\npear\npear\npear\n');
prints('sort -f -u fruit', 'apple\nBanana\npear\n');
prints('sort -r -u fruit', 'pear\napple\nBanana\n');
prints('sort -n -r numbers | head -n 2', '12\n11\n');
file('scores', 'bob:7\nann:12\ncarl:7\n');
prints('sort -t : -k2 -n scores', 'bob:7\ncarl:7\nann:12\n');
prints('sort -t : -k2,2nr -k1,1 scores', 'ann:12\nbob:7\ncarl:7\n');
prints('cat fruit | sort - | head -n 1', 'Banana\n');
file('inplace', 'b\na\n');
prints('sort -o inplace inplace', '');
eq(read('inplace'), 'a\nb\n');
prints('sort -c inplace', '');
failsWith('sort -c fruit', 1, 'sort: fruit:2: disorder: apple');
failsWith('sort nope', 1, 'sort: nope: No such file or directory');

// ── uniq and the acceptance pipeline ───────────────────────────────────────────────────────────────────────────────
prints('cat fruit | sort | uniq | wc -l', '3\n');
prints('sort fruit | uniq -c', '      1 Banana\n      2 apple\n      3 pear\n');
prints('sort fruit | uniq -d', 'apple\npear\n');
prints('sort fruit | uniq -u', 'Banana\n');
file('case', 'a\nA\nb\n');
prints('uniq -i case', 'a\nb\n');
file('fields', '1 x\n2 x\n3 y\n');
prints('uniq -f 1 fields', '1 x\n3 y\n');
prints('uniq case out', '');
eq(read('out'), 'a\nA\nb\n');
failsWith('uniq nope', 1, 'uniq: nope: No such file or directory');

// ── tee ────────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('echo x | tee copy', 'x\n');
eq(read('copy'), 'x\n');
prints('echo y | tee -a copy other', 'y\n');
eq(read('copy'), 'x\ny\n');
eq(read('other'), 'y\n');
let tee = bash('echo z | tee no/such copy');
eq(tee.out, 'z\n', 'the other outputs still get it');
eq(tee.status, 1);
eq(read('copy'), 'z\n');

// ── grep ───────────────────────────────────────────────────────────────────────────────────────────────────────────
file('text', 'cat\nconcat\nthe cat sat\ndog\n');
prints('grep -w cat text', 'cat\nthe cat sat\n');
prints('grep -x cat text', 'cat\n');
prints('grep -o "c.t" text', 'cat\ncat\ncat\n');
prints('grep -n -e dog -e sat text', '3:the cat sat\n4:dog\n');
prints('grep -m 1 cat text', 'cat\n');
prints('grep -c -v cat text', '1\n');
prints('grep -H dog text', 'text:dog\n');
prints('grep -h dog text text', 'dog\ndog\n');
// As in GNU grep the status says whether a line matched, also with -L.
eq(bash('grep -L zzz text').out, 'text\n');
eq(bash('grep -L zzz text').status, 1);
prints('grep -l dog text open', 'text\n');
prints('grep -A 1 -n concat text', '2:concat\n3-the cat sat\n');
prints('grep -B 1 dog text', 'the cat sat\ndog\n');
prints('grep -C 1 -w the text', 'concat\nthe cat sat\ndog\n');
prints('grep -A 0 -e "^cat" -e dog text', 'cat\ndog\n');
prints('grep -B 0 -A 1 -e "^cat" -e dog text', 'cat\nconcat\n--\ndog\n');
prints('cat text | grep dog -', 'dog\n');
prints('grep -q dog text', '');
eq(bash('grep -q zzz text').status, 1);
eq(bash('grep -q dog nope text').status, 0);
eq(bash('grep -s dog nope').err, '');
eq(bash('grep -s dog nope').status, 2);
failsWith('grep', 2, 'grep: missing argument <pattern>');
fs.mkdirSync('/work/tree/sub', { recursive: true });
file('tree/sub/f', 'needle\n');
prints('grep -R needle tree', 'tree/sub/f:needle\n');
prints('cd tree; grep -r needle', 'sub/f:needle\n');
prints('cd tree; grep -r needle .', './sub/f:needle\n');
file('tree/sub/g', 'NEEDLE.\nneedles\n');
prints('grep -r -i needle tree', 'tree/sub/f:needle\ntree/sub/g:NEEDLE.\ntree/sub/g:needles\n');
prints('grep -r -F -i "needle." tree', 'tree/sub/g:NEEDLE.\n');
failsWith('grep needle tree', 2, 'grep: tree: Is a directory');
prints('echo concat | grep -o -e cat -e concat -e nca', 'concat\n');

// ── df / du ────────────────────────────────────────────────────────────────────────────────────────────────────────
let df = bash('df');
eq(df.status, 0, df.err);
assert(/^Filesystem +1K-blocks +Used +Avail +Use% +Mounted on\n/.test(df.out), df.out);
assert(/\nhdd +\d+ +\d+ +\d+ +\d+% \/\n/.test(df.out), df.out);
assert(/\nrom +- +- +- +- \/rom\n/.test(df.out), df.out);
assert(/^[^\n]+\nrom[^\n]+\/rom\n$/.test(bash('df /rom/lang/js/os').out), 'df of a file: its file system only');
assert(/\nhdd[^\n]+ \/\n$/.test(bash('df -h .').out), bash('df -h .').out);
failsWith('df nope', 1, 'df: nope: No such file or directory');

fs.mkdirSync('/work/space/inner', { recursive: true });
file('space/a', 'x'.repeat(2000));
file('space/inner/b', 'y');
prints('du -b space', '1\tspace/inner\n2001\tspace\n');
prints('du space', '1\tspace/inner\n4\tspace\n');
prints('du -s -b space', '2001\tspace\n');
prints('du -a -b space', '2000\tspace/a\n1\tspace/inner/b\n1\tspace/inner\n2001\tspace\n');
prints('du -d 0 -b -c space space/a', '2001\tspace\n2000\tspace/a\n4001\ttotal\n');
prints('du -sh space', '3.5K\tspace\n');
failsWith('du nope', 1, "du: cannot access 'nope': No such file or directory");

// ── find ───────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('find space', 'space\nspace/a\nspace/inner\nspace/inner/b\n');
prints('find space -type d', 'space\nspace/inner\n');
prints('find space -type f -name "?"', 'space/a\nspace/inner/b\n');
prints('find space -iname "INN*"', 'space/inner\n');
prints('find space -path "*/inner/*"', 'space/inner/b\n');
prints('find space -maxdepth 1 -mindepth 1', 'space/a\nspace/inner\n');
prints('find space -size +1k', 'space/a\n');
prints('find space ! -type d -a -name a', 'space/a\n');
prints('find space -name inner -prune -o -type f -print', 'space/a\n');
prints('find space \\( -name a -o -name b \\) -exec echo got {} \\;', 'got space/a\ngot space/inner/b\n');
prints('find space -type f -exec echo {} +', 'space/a space/inner/b\n');
prints('cd space; find -name b', './inner/b\n');
file('space/inner/new', '');
prints('find space -empty', 'space/inner/new\n');
prints('find space -name inner -o -name new | wc -l', '2\n');
prints('find space/inner -delete', '');
eq(fs.existsSync('/work/space/inner'), false);
failsWith('find nope', 1, "find: 'nope': No such file or directory");
failsWith('find . -bogus', 2, "find: unknown predicate '-bogus'");
failsWith('find . -name', 2, "find: missing argument to '-name'");

// ── which ──────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('which ls', '/rom/lang/js/os/bin/ls\n');
prints('which cd', 'cd: shell built-in command\n');
prints('which dir', 'dir: aliased to ls\n');
prints('which -a kill', 'kill: shell built-in command\n/rom/lang/js/os/bin/kill\n');
failsWith('which nope', 1, 'which: no nope in (');

// ── sleep ──────────────────────────────────────────────────────────────────────────────────────────────────────────
let started = Date.now();
prints('sleep 0.1 0.1s 0.001m', '');
assert(Date.now() - started >= 200, 'sleep waits');
failsWith('sleep 1x', 2, "sleep: invalid time interval '1x'");
failsWith('sleep -1', 2, "sleep: invalid time interval '-1'");

// ── date ───────────────────────────────────────────────────────────────────────────────────────────────────────────
prints('date -u -d @0', 'Thu Jan  1 00:00:00 UTC 1970\n');
prints('date -u -d @1700000000 "+%F %T %j %y %I%p %A %B %s %%"', '2023-11-14 22:13:20 318 23 10PM Tuesday November 1700000000 %\n');
prints('date -u -d 2026-12-07T14:03:00Z -R', 'Mon, 07 Dec 2026 14:03:00 +0000\n');
prints('date -u -I -d @86400', '1970-01-02\n');
eq(bash('date +%Y').out, new Date().getFullYear() + '\n');
eq(bash('date -r fruit +%s').out, Math.floor(fs.statSync('/work/fruit').mtimeMs / 1000) + '\n');
let game = bash('date -g');
assert(/^Day \d+ \d\d:\d\d\n$/.test(game.out), game.out + game.err);
assert(/^\d+\n$/.test(bash('date -g +%j').out), 'the day of the world');
failsWith('date -g -d @0', 2, 'date: -g takes neither -d nor -r');
failsWith('date -d yesterdayish', 1, "date: invalid date 'yesterdayish'");
failsWith('date 0101', 1, 'date: cannot set the date');

// ── env ────────────────────────────────────────────────────────────────────────────────────────────────────────────
file('greet.js', 'console.log(process.env.GREETING, process.argv.slice(2).join(" "));\n');
prints('env GREETING=hi ./greet.js -n --x', 'hi -n --x\n');
prints('env GREETING=hi | grep GREETING', 'GREETING=hi\n');
prints('GREETING=yo env | grep GREETING', 'GREETING=yo\n');
prints('env GREETING=hi bash -c \'echo $GREETING; GREETING=bye; echo $GREETING\'', 'hi\nbye\n');
prints('GREETING=one bash -c \'unset GREETING; echo "[$GREETING]"\'', '[]\n');
prints('export A=1; env | grep -x A=1; unset A', 'A=1\n');
failsWith('env X=1 nope', 127, "env: 'nope': No such file or directory");
eq(bash('env GREETING=hi grep zzz fruit').status, 1, 'the status of the program');

// ── Review findings ────────────────────────────────────────────────────────────────────────────────────────────────
prints('true | sort', '');
prints('true | uniq -c', '');
prints('true | head', '');
prints('true | tail', '');
prints('true | wc', '      0       0       0\n');
prints('tail -c +4 numbers | head -n 2', '\n3\n');
prints('cat numbers | head -c 3', '1\n2');
prints('cat numbers | head -c -24', '1\n2');
failsWith('head -n 0 nope', 1, 'head: nope: No such file or directory');
prints('head -n 0 numbers', '');

file('wide', 'a\tb\n\u{1F600}\u{1F600}\n');
prints('wc -L wide', '9 wide\n');

file('blanks', 'x  b\ny a\n');
prints('sort -k2 blanks', 'x  b\ny a\n');
prints('sort -b -k2 blanks', 'y a\nx  b\n');
file('stable', 'b 1\na 1\nc 0\n');
prints('sort -k2 stable', 'c 0\na 1\nb 1\n');
prints('sort -s -k2 stable', 'c 0\nb 1\na 1\n');
file('chars', 'ab9\nzz1\n');
prints('sort -k1.3 chars', 'zz1\nab9\n');
prints('sort -k1.2,1.2 chars', 'ab9\nzz1\n');

fs.mkdirSync('/work/rmt/d1/inner', { recursive: true });
fs.mkdirSync('/work/rmt/d2', { recursive: true });
file('rmt/keep', 'k');
let removed = bash('find rmt -name "d*" -exec rm -r {} \\;');
eq(removed.status, 1, removed.err);
assert(removed.err.includes('find: rmt/d1: No such file or directory'), removed.err);
assert(removed.err.includes('find: rmt/d2: No such file or directory'), 'the run goes on: ' + removed.err);
prints('find rmt', 'rmt\nrmt/keep\n');

prints('date -d 2026-12-07 "+%F %T"', '2026-12-07 00:00:00\n');
prints('date -d "2026-03-05 06:07" "+%-d/%-m %H:%M [%_d] [%0e] %-H"', '5/3 06:07 [ 5] [05] 6\n');
failsWith('date -d 2026-02-30', 1, "date: invalid date '2026-02-30'");
prints('date -g -I', '1969-12-31\n');

fs.writeFileSync('/work/die.js', "process.kill(process.pid, 'SIGTERM');\n");
eq(bash('env X=1 ./die.js').status, 143, 'a child ended by a signal');

fs.mkdirSync('/work/bin', { recursive: true });
file('bin/hi.js', 'console.log("hi from", process.env.PATH);\n');
prints('env PATH=/work/bin hi', 'hi from /work/bin\n');
prints('PATH=/work/bin hi', 'hi from /work/bin\n');
prints('env PATH=/work/bin:/rom/lang/js/os/bin which hi', '/work/bin/hi\n');

// A subshell's unset of its own variable leaves the computer's one alone.
prints('export A=shared; A=mine bash -c \'unset A; echo "[$A]"; env | grep -c ^A=; true\'; echo $A; unset A', '[]\n0\nshared\n');

console.log('coreutils ok');
