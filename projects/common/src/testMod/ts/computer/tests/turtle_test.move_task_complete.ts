// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A turtle movement suspends the program until the standard task_complete event arrives, and returns true; a blocked
// move rejects with an error with a code (D9).
import system from 'system';
import turtle from 'turtle/promises';

let completions = 0;
system.on('task_complete', function () { completions++; });

// setImmediate callbacks only run once the program yields, so this proves forward() suspended.
let ranWhileSuspended = false;
setImmediate(function () { ranWhileSuspended = true; });

const moved = await turtle.forward();
test.assert(ranWhileSuspended, 'Other work ran while the move was in flight');
test.eq(true, moved, 'Moved forward');

const blocked = await turtle.forward().then(() => null, (e: Error & { code?: string }) => e);
test.assert(blocked instanceof Error, 'Blocked move fails');
test.eq('ERR_TURTLE_OBSTRUCTED', blocked!.code);
test.eq('Movement obstructed', blocked!.message);

test.assert(completions >= 1, 'Moves completed through task_complete events');

export {};
