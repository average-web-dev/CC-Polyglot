// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A mechanical hand holds a shield up over 40 real ticks: meanwhile the shield stays in its slot for the program (and
// hoppers), as without a running command.
import system from 'system';
import systemPromises from 'system/promises';
import turtle from 'turtle';
import turtlePromises from 'turtle/promises';

let start = system.clock();
// `sneak` left out: a missing key of an options record is allowed (it failed on Fabric before jspecify was bundled).
let use = turtlePromises.use(undefined, { ticks: 40 });
await systemPromises.sleep(10);
test.eq(1, turtle.getItemCount(1), 'the shield stays in its slot while held');
test.eq('minecraft:shield', turtle.getItemDetail(1)?.name);

let result = await use;
test.eq(true, result.success, result.success ? undefined : result.reason);
test.assert(system.clock() - start >= 1.9, `held for ${system.clock() - start} s`);
test.eq(1, turtle.getItemCount(1), 'the shield is back in its slot');

export {};
