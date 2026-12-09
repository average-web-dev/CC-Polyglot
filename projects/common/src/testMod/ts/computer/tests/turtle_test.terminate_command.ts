// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Ctrl+C while a turtle command is in flight ends the program; the queued move still runs and the turtle keeps
// working. The program is a child process that gets SIGINT.
import fs from 'fs';
import { spawn } from 'child_process';
import turtleP from 'turtle/promises';
import systemPromises from 'system/promises';

fs.writeFileSync('/mover.js', [
    "const turtle = require('turtle');",
    "if (!turtle.forward().success) process.exit(3);",
    "console.log('moved');",
    "turtle.forward();",
    "process.exit(4);",
].join('\n'));
let child = spawn('/mover.js', [], { stdio: 'pipe' });
let out = '';
child.stdout!.on('data', (data: string) => { out += data; });
for (let ticks = 0; ticks < 200 && !out.includes('moved'); ticks++) await systemPromises.sleep(1);
test.eq('moved\n', out, 'First move');
// The second move is queued now and its animation takes several ticks.
await systemPromises.sleep(2);
child.kill('SIGINT');
let code = await new Promise<number | null>((resolve) => child.on('exit', (status: number | null) => resolve(status)));
test.eq('SIGINT', child.signalCode, 'the program ended by SIGINT (exit ' + code + ')');

// Terminating doesn't cancel the queued move (it still runs), and the turtle keeps working afterwards.
test.eq(true, (await turtleP.back()).success, 'Turtle still runs commands');

export {};
