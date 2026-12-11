// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Placed tanks are fluid_storage devices (#81): one with 3000 mB of water, one empty, 8000 mB each.
import peripheral from 'peripheral';
import systemPromises from 'system/promises';

// Right after the test structure is placed, the tanks' devices are not valid yet (their block entity counts as
// removed) and their methods return null: wait a few ticks.
await systemPromises.sleep(5);

let tanks = peripheral.find('fluid_storage');
test.eq(2, tanks.length, 'two tanks');
let full = tanks.find((tank) => tank.tanks().size > 0);
let empty = tanks.find((tank) => tank !== full);
if (full === undefined || empty === undefined) throw new Error('expected a full and an empty tank');

test.eq('minecraft:water', full.tanks().get(0)?.name);
test.eq(3000, full.tanks().get(0)?.amount);
test.eq(8000, empty.getCapacity());
test.eq(8000, full.getTanks()[0]?.capacity);

test.eq(1000, full.pushFluid(empty.id, 1000), 'push a bucket');
test.eq(2000, full.tanks().get(0)?.amount);
test.eq(1000, empty.tanks().get(0)?.amount);
test.eq(0, full.pushFluid(empty.id, 100, 'minecraft:lava'), 'no lava to push');
