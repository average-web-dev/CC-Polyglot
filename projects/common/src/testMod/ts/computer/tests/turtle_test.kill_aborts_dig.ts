// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A child process digs obsidian with a diamond pickaxe (141 ticks) and is killed with SIGKILL meanwhile: the dig is
// aborted with it, so the turtle is free again at once and the obsidian stays.
import fs from 'fs';
import { spawn } from 'child_process';
import system from 'system';
import systemPromises from 'system/promises';
import turtle from 'turtle/promises';

// Test computers share id 0 and with it their files: a name no other test uses.
fs.writeFileSync('/kill_digger.js', [
    "const turtle = require('turtle/promises');",
    "turtle.dig().then(() => process.exit(4));",
    "console.log('digging');",
].join('\n'));
let child = spawn('/kill_digger.js', [], { stdio: 'pipe' });
let exited = new Promise<string | null>((resolve) => child.on('exit', (_code: number | null, signal: string | null) => resolve(signal)));
let out = '';
child.stdout!.on('data', (data: string) => { out += data; });
for (let ticks = 0; ticks < 200 && !out.includes('digging'); ticks++) await systemPromises.sleep(1);
test.eq('digging\n', out, 'The child started digging');

await systemPromises.sleep(20);
child.kill('SIGKILL');
test.eq('SIGKILL', await exited, 'the program ended by the signal');

// The aborted dig no longer holds the queue: a turn runs well within the rest of the dig's 141 ticks.
let start = system.clock();
test.eq(true, (await turtle.turnLeft()).success, 'the turtle turns');
test.assert(system.clock() - start < 2, `the turn waited ${system.clock() - start} s`);

export {};
