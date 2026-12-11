// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// turtle/promises: commands return promises settled through task_complete; async.run drives a generator (yield =
// await).
import async from 'async';
import turtleP from 'turtle/promises';

// The command starts without blocking the program.
let running = true;
let settledWhileRunning: boolean | null = null;
const pending = turtleP.forward();
pending.then(function () { settledWhileRunning = running; });
running = false;
test.assert(pending instanceof Promise, 'forward() returns a promise');
test.eq(true, await pending, 'Moved forward');
test.eq<boolean | null>(false, settledWhileRunning, 'The program kept running while the move was in flight');

// Several commands at once: they are queued, and Promise.all waits for all of them.
const turns = await Promise.all([turtleP.turnLeft(), turtleP.turnRight()]);
test.eq(true, turns[0] && turns[1], 'Turned left and right');

// A plain generator function driven by async.run (yield = await), rather than a TypeScript `async` function. A blocked
// move rejects with the error (D9), which the generator sees thrown at its yield.
const result = await async.run(function* () {
    try {
        yield turtleP.forward();
        return null;
    } catch (e) {
        return e as Error & { code?: string };
    }
});
test.assert(result instanceof Error, 'Blocked move fails');
test.eq('ERR_TURTLE_OBSTRUCTED', result!.code);
test.eq('Movement obstructed', result!.message);

export {};
