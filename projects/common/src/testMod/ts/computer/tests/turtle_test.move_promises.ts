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
test.eq(true, (await pending).success, 'Moved forward');
test.eq<boolean | null>(false, settledWhileRunning, 'The program kept running while the move was in flight');

// Several commands at once: they are queued, and Promise.all waits for all of them.
const turns = await Promise.all([turtleP.turnLeft(), turtleP.turnRight()]);
test.eq(true, turns[0].success && turns[1].success, 'Turned left and right');

// A plain generator function driven by async.run (yield = await), rather than a TypeScript `async` function.
const result = await async.run(function* () {
    let blocked: Result = yield turtleP.forward();
    return { blocked: blocked };
});
test.eq(false, result.blocked.success, 'Blocked move fails');
test.eq('Movement obstructed', (result.blocked as { reason?: string }).reason);

export {};
