// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The right hand holds a shield up over 40 real ticks: meanwhile the shield stays in that hand for the program, as
// without a running command.
import system from 'system';
import systemPromises from 'system/promises';
import turtle from 'turtle';
import turtlePromises from 'turtle/promises';

let start = system.clock();
// `sneak` left out: a missing key of an options record is allowed (it failed on Fabric before jspecify was bundled).
let use = turtlePromises.use(undefined, { ticks: 40 });
await systemPromises.sleep(10);
test.eq('minecraft:shield', turtle.getHand('right')?.name, 'the shield stays in the hand while held');

let result = await use;
test.eq(true, result, 'the shield was used');
test.assert(system.clock() - start >= 1.9, `held for ${system.clock() - start} s`);
test.eq('minecraft:shield', turtle.getHand('right')?.name, 'the shield is still in the hand');

export {};
