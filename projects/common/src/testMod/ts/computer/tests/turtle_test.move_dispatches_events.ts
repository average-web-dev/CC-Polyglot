// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Other events are dispatched to listeners while the program awaits a multi-tick move (turtle/promises: on GraalJS the
// synchronous form blocks the whole process, listeners included).
import system from 'system';
import turtle from 'turtle/promises';

let moving = false;
let timer = -1;
const seen: string[] = [];
system.on('timer', function (id) { if (moving && id === timer) seen.push('timer'); });
system.on('redstone', function () { if (moving) seen.push('redstone'); });

// The first move completes on the next tick, but starts an 8 tick animation. The next command only runs once that
// animation has finished.
test.eq(true, (await turtle.forward()).success, 'First move');

// The gametest places a redstone block next to the turtle once it sees this marker.
test.ok('moving');
timer = system.startTimer(0.1);
moving = true;
const result = await turtle.forward();
moving = false;

test.eq(true, result.success, 'Second move');
test.assert(seen.indexOf('timer') >= 0, 'Timer fired during the move (saw ' + JSON.stringify(seen) + ')');
test.assert(seen.indexOf('redstone') >= 0, 'Redstone changed during the move (saw ' + JSON.stringify(seen) + ')');

export {};
