// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// commands and exec on a command computer, and the commands module's exec / spawn.
import { spawnSync } from 'child_process';
import commands from 'commands';
import commandsPromises from 'commands/promises';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/bin/command/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let list = run('commands', 'say');
test.eq(0, list.status, list.err);
test.eq('say\n', list.out);
test.assert(run('commands').out.split('\n').indexOf('time') >= 0, 'every command is listed');

let ok = run('exec', 'time', 'set', 'day');
test.eq(0, ok.status, ok.err);

let bad = run('exec', 'nosuchcommand');
test.eq(1, bad.status, 'a failing command exits with 1');
test.assert(bad.err.startsWith('Unknown or incomplete command'), 'the command\'s error is on stderr: ' + bad.err);

// exec: messages on stdout, a failure throws with the output attached.
let query = commands.exec('time query gametime');
test.assert(/^The game time is \d+ tick\(s\)\n$/.test(query.stdout), 'stdout: ' + query.stdout);
test.eq('', query.stderr);
test.eq(1, query.affected);

function failure(run: () => unknown): CommandError {
    try {
        run();
    } catch (error: unknown) {
        return error as CommandError;
    }
    throw new Error('expected an error');
}
let error = failure(() => commands.exec('nosuchcommand'));
test.eq('ERR_COMMAND_FAILED', error.code);
test.eq('nosuchcommand', error.command);
test.eq('', error.stdout);
test.assert(error.stderr.startsWith('Unknown or incomplete command'), 'stderr: ' + error.stderr);
test.assert(error.message.startsWith('Command failed: nosuchcommand: Unknown'), 'message: ' + error.message);
test.eq(1, error.status);
test.eq(0, error.affected);

let promised = await commandsPromises.exec('time query gametime');
test.assert(promised.stdout.startsWith('The game time is'), 'promises: ' + promised.stdout);
let rejected = await commandsPromises.exec('nosuchcommand').then(() => undefined, (e: CommandError) => e);
test.eq('ERR_COMMAND_FAILED', rejected?.code);

// spawn: the output as one chunk, then 'exit' and 'close'.
function spawned(command: string): Promise<{ events: string[]; out: string; err: string; child: CommandProcess }> {
    return new Promise((resolve) => {
        let child = commands.spawn(command);
        let events: string[] = [];
        let out = '';
        let err = '';
        child.stdout.on('data', (chunk) => { out += chunk; });
        child.stdout.on('end', () => events.push('stdout end'));
        child.stderr.on('data', (chunk) => { err += chunk; });
        child.stderr.on('end', () => events.push('stderr end'));
        child.on('exit', (code) => events.push('exit ' + code));
        child.on('close', (code) => {
            events.push('close ' + code);
            resolve({ events, out, err, child });
        });
    });
}
let good = await spawned('time query gametime');
test.eq('stdout end,stderr end,exit 0,close 0', good.events.join());
test.assert(good.out.startsWith('The game time is'), 'spawn stdout: ' + good.out);
test.eq(0, good.child.exitCode);
test.eq(1, good.child.affected);
let failed = await spawned('nosuchcommand');
test.eq('stdout end,stderr end,exit 1,close 1', failed.events.join());
test.assert(failed.err.startsWith('Unknown or incomplete command'), 'spawn stderr: ' + failed.err);
test.eq(0, failed.child.affected);

test.eq(2, run('exec').status, 'usage');
// The turtle programs are not for this computer.
test.eq('go: requires a turtle\n', spawnSync('/rom/bin/turtle/go', ['forward'], { stdio: 'pipe' }).stderr);

export {};
