// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The programs wget and curl against the test HTTP server of the core HTTP tests (the port is in /server.js). Run by
// WebGlobalsHttpTest.

import * as prelude from './prelude';
import fs from 'fs';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

const { port } = require('/server.js') as { port: number };
const base = 'http://127.0.0.1:' + port;

function run(name: string, ...args: string[]): { status: number | null; out: string; err: string } {
    let result = spawnSync('/rom/lang/js/os/bin/' + name, args, { stdio: 'pipe', cwd: '/work' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

fs.mkdirSync('/work', { recursive: true });

// ── wget ──
let saved = run('wget', base + '/json', 'data.json');
eq(saved.status, 0, saved.err);
eq(fs.readFileSync('/work/data.json', 'utf8'), '{"hello":"world","list":[1,2,3]}');
eq(saved.out, `Downloading ${base}/json\nSaved 32 bytes to data.json\n`);

eq(run('wget', '-q', base + '/json').out, '', '-q is quiet');
eq(fs.readFileSync('/work/json', 'utf8'), '{"hello":"world","list":[1,2,3]}', 'the name comes from the URL');
eq(run('wget', '-q', '-O', 'other.txt', base + '/json').status, 0);
eq(fs.existsSync('/work/other.txt'), true);
eq(run('wget', '-q', base + '/').status, 0);
eq(fs.readFileSync('/work/index.html', 'utf8'), 'Hello, world!', 'index.html for a URL without a file name');

// An existing file is kept unless -f (or an explicit -O) says otherwise.
fs.writeFileSync('/work/json', 'mine');
let kept = run('wget', '-q', base + '/json');
eq(kept.status, 1);
eq(kept.err, 'wget: json: File exists (-f overwrites it)\n');
eq(fs.readFileSync('/work/json', 'utf8'), 'mine');
eq(run('wget', '-q', '-f', base + '/json').status, 0);
eq(fs.readFileSync('/work/json', 'utf8'), '{"hello":"world","list":[1,2,3]}');
fs.writeFileSync('/work/other.txt', 'mine');
eq(run('wget', '-q', '-O', 'other.txt', base + '/json').status, 0, '-O names the file explicitly');
eq(fs.readFileSync('/work/other.txt', 'utf8'), '{"hello":"world","list":[1,2,3]}');

// A name from the URL never leaves the working directory.
eq(run('wget', '-q', base + '/..%2Fescaped.txt').status, 0);
eq(fs.readFileSync('/work/escaped.txt', 'utf8'), 'escaped');
eq(fs.existsSync('/escaped.txt'), false);
let badName = run('wget', '-q', base + '/%zz');
eq(badName.status, 1);
eq(badName.err, 'wget: ' + base + '/%zz: cannot make a file name from the url\n');

let missing = run('wget', '-q', base + '/status/404', 'nothing.txt');
eq(missing.status, 1);
eq(missing.err, `wget: ${base}/status/404: 404 Not Found\n`);
eq(fs.existsSync('/work/nothing.txt'), false, 'nothing is saved on an error');
eq(run('wget', 'http://127.0.0.1:1/x', '-q').status, 1, 'a refused connection');
eq(run('wget').status, 2);
eq(run('wget', 'not a url').status, 2);
eq(run('wget', '--nope', base).status, 2);

// wget run: downloads a program, runs it with the arguments and deletes it
let ran = run('wget', 'run', base + '/script.js', 'a', 'b');
eq(ran.status, 0, ran.err);
eq(ran.out, 'ran a,b\n');
eq((fs.readdirSync('/tmp') as string[]).filter((name) => name.startsWith('wget-')).length, 0, 'the program is deleted');

// ── curl ──
let json = run('curl', base + '/json');
eq(json.status, 0, json.err);
eq(json.out, '{"hello":"world","list":[1,2,3]}');
eq(run('curl', '-o', 'curl.json', base + '/json').out, '');
eq(fs.readFileSync('/work/curl.json', 'utf8'), '{"hello":"world","list":[1,2,3]}');

let headers = run('curl', '-i', base + '/status/201');
eq(headers.out.split('\n')[0], 'HTTP 201 Created');
eq(headers.out.indexOf('\n\ncreated') > 0, true, 'a blank line separates the headers and the body');

let info = JSON.parse(run('curl', '-X', 'PUT', '-H', 'X-Test: yes', '-d', 'payload', base + '/info').out);
eq(info.method, 'PUT');
eq(info.headers['x-test'], 'yes');
eq(info.body, 'payload');
eq(JSON.parse(run('curl', '-d', 'x', base + '/info').out).method, 'POST', '-d defaults to POST');
eq(JSON.parse(run('curl', base + '/info').out).method, 'GET');

eq(run('curl', base + '/redirect').out, '', 'a redirect is the answer without -L');
eq(run('curl', '-i', base + '/redirect').out.split('\n')[0], 'HTTP 302 Found');
eq(run('curl', '-L', base + '/redirect').out, 'Hello, world!', '-L follows it');

eq(run('curl', base + '/status/404').status, 0, 'an HTTP error is an answer');
eq(run('curl', base + '/status/404').out, 'nothing here');
let failed = run('curl', '-f', base + '/status/404');
eq(failed.status, 22);
eq(failed.err, `curl: ${base}/status/404: 404 Not Found\n`);
eq(failed.out, '', '-f: no body of an error');
eq(run('curl', '-f', '-i', base + '/status/404').out, '', '-f: no headers either');

// A body is bytes, not text: to a file and to stdout (here also a file)
let binary = [0, 255, 128, 10, 200, 65];
eq(run('curl', '-o', 'curl.bin', base + '/binary').status, 0);
eq(Array.from(fs.readFileSync('/work/curl.bin') as Uint8Array).join(), binary.join());
let { FileWriteStream } = require('/rom/lang/js/lib/internal/stream') as any;
let toFile = spawnSync('/rom/lang/js/os/bin/curl', [base + '/binary'], { stdio: ['ignore', new FileWriteStream('/work/stdout.bin', { flags: 'w' }), 'pipe'], cwd: '/work' });
eq(toFile.status, 0, toFile.stderr);
eq(Array.from(fs.readFileSync('/work/stdout.bin') as Uint8Array).join(), binary.join(), 'raw bytes on stdout');
let refused = run('curl', 'http://127.0.0.1:1/');
eq(refused.status, 1);
eq(refused.err.startsWith('curl: http://127.0.0.1:1/: '), true, refused.err);
eq(run('curl', '-s', 'http://127.0.0.1:1/').err, '', '-s: no messages');
eq(run('curl', '-s', 'http://127.0.0.1:1/').status, 1);
eq(run('curl').status, 2);
eq(run('curl', '-H', 'broken', base).status, 2);
eq(run('curl', '-X').status, 2);
