// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Ctrl+C while a turtle command is in flight ends the program; the queued move still runs and the turtle keeps
// working. On Rhino the program is a parallel.waitFor* thread (as the shell runs it) that gets Error("Terminated");
// on GraalJS it is a child process that gets SIGINT.
import fs from 'fs';
import { spawn } from 'child_process';
import parallel from 'parallel';
import turtle from 'turtle';
import turtleP from 'turtle/promises';
import systemPromises from 'system/promises';

const RHINO = (require('internal/kernel') as { engine(): string }).engine() === 'rhino';

if (RHINO) {
    let error: unknown = null;
    try {
        parallel.waitForAny(function () {
            // Start an animation, so the next command stays queued for several ticks.
            test.eq(true, turtle.forward().success, 'First move');
            // Delivered once this thread has parked in the next forward(), and before that move completes.
            test.queueEvent('terminate');
            turtle.forward();
            test.fail('forward() returned instead of being terminated');
        });
    } catch (e) {
        error = e;
    }

    test.assert(error instanceof Error, 'Terminate throws an Error (got ' + error + ')');
    test.eq('Terminated', error.message);
} else {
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
}

// Terminating doesn't cancel the queued move (it still runs), and the turtle keeps working afterwards.
test.eq(true, (await turtleP.back()).success, 'Turtle still runs commands');

export {};
