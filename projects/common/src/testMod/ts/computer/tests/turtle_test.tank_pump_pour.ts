// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A tank module of a turtle (#81, #97): its turtle_module device (a fluid_storage) pumps and pours fluids from and into the world, a
// cauldron and buckets, burns lava, and the tank keeps its fluid when it is taken out.
// In front: a water source (walled in). Above: an empty cauldron.
// Slots at the start: 0 a tank, 1 two empty buckets, 2 and 4 a lava bucket.
import { spawnSync } from 'child_process';
import peripheral from 'peripheral';
import system from 'system';
import turtle from 'turtle';

function refuel(...args: string[]) {
    let result = spawnSync('/rom/bin/turtle/refuel', args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

/** Run `action` and return the error's code. */
function errorCode(action: () => unknown): unknown {
    try {
        action();
    } catch (e) {
        return (e as { code?: unknown }).code;
    }
    return 'no error';
}

type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;

/** The tank module's device. */
function findTank(): Tank | undefined {
    let [device] = peripheral.find('turtle_module', (d) => d.types.includes('fluid_storage'));
    return device as Tank | undefined;
}

/** A tank's fluid, or null if it is empty. */
function contents(tank: Tank): FluidBasicDetail | null {
    return tank.tanks().values().next().value ?? null;
}

/** A tank's fluid as text, for comparing. */
function fluid(tank: Tank): string {
    let held = contents(tank);
    return held === null ? 'empty' : `${held.name} ${held.amount}`;
}

/** The first slot holding `name`. */
function slotOf(name: string): number {
    for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
        if (turtle.getItemDetail(slot)?.name === name) return slot;
    }
    throw new Error(`no ${name} in the inventory`);
}

turtle.select(0);
let name = turtle.equipModule();

let tank = findTank()!;
test.assert(tank !== undefined, 'a turtle_module device with a fluid_storage');
test.eq(name, tank.id, 'equipModule returns its name');
// The device's type is the placed block's, else the item's id, and its id is named after it; the carrier and what the
// item holds are further types.
test.eq('cc_polyglot:tank', tank.types[0]);
test.assert(tank.types.includes('turtle_module'), `types: ${tank.types.join(', ')}`);
test.assert(tank.id.startsWith('cc_polyglot:tank_'), `id: ${tank.id}`);
test.eq(8000, tank.getCapacity());
test.eq(null, contents(tank), 'empty at first');
test.eq(0, tank.pour(), 'nothing to pour');

// The world and a cauldron.
test.eq(0, tank.pump(500), 'a source is a whole bucket');
test.eq(1000, tank.pump(), 'pump the water source');
test.eq('minecraft:water 1000', fluid(tank));
test.eq(0, tank.pump(), 'the source is gone');

test.eq(1000, tank.pourUp(), 'pour into the cauldron');
test.eq(null, contents(tank));
test.eq(1000, tank.pumpUp(), 'pump the cauldron empty');

// Buckets: one of the two is filled, and goes elsewhere into the inventory.
test.eq(1000, tank.fill(1), 'fill a bucket');
test.eq(1, turtle.getItemCount(1), 'one empty bucket left');
test.eq(null, contents(tank));
let water = slotOf('minecraft:water_bucket');
test.eq(1000, tank.drain(water), 'drain the water bucket');
test.eq('minecraft:bucket', turtle.getItemDetail(water)?.name);
test.eq(0, tank.drain(water), 'an empty bucket has nothing to drain');

// Back into the world, as a source block.
test.eq(1000, tank.pour(), 'pour a water source');
test.eq(null, contents(tank));

// Lava: burnt in the turtle's burner (the gametest burns a bucket within a tick); a tank of lava does not take water.
test.eq(1000, tank.drain(2), 'drain the lava bucket');
test.eq('ERR_TURTLE_NO_SPACE', errorCode(() => tank.pump()), 'water into a tank of lava');
let energy = turtle.getEnergy();
test.eq(1000, tank.burn(), 'light the lava');
while (turtle.getBurner().burning) system.sleep(1);
let perBucket = turtle.getEnergy() - energy;
test.assert(perBucket > 0, 'the turtle got energy');
test.eq(0, tank.burn(), 'nothing left to burn');

// The refuel program burns from the tank: just what --until needs, a count of millibuckets, then the rest (a turtle
// holds more than two buckets of lava).
let empty = refuel('--tank');
test.eq(1, empty.status);
test.eq('refuel: the tanks are empty\n', empty.err);

test.eq(1000, tank.drain(4), 'drain the second lava bucket');
let until = refuel('--tank', '--until', String(turtle.getEnergy() + 1));
test.eq(0, until.status, until.err);
test.assert(/^Burnt 1 mB; energy is \d+ \/ \d+\n$/.test(until.out), until.out);
let count = refuel('-t', '100');
test.eq(0, count.status, count.err);
test.assert(/^Burnt 100 mB;/.test(count.out), count.out);
let full = refuel('-t');
test.eq(0, full.status, full.err);
test.eq(2 * perBucket, turtle.getEnergy(), 'both buckets of lava burnt');
test.eq(null, contents(tank), 'all the lava burnt (1 + 100 + 899 mB)');

test.eq(1000, tank.pump(), 'pump the water source again');
test.eq('ERR_TURTLE_NOT_FUEL', errorCode(() => tank.burn()), 'water is no fuel');
test.eq('ERR_TURTLE_NOT_FUEL', errorCode(() => tank.feedBurner(true)), 'nor does water feed the burner');

// Taken out into the empty slot 3: the tank keeps its water, and has it again once plugged in.
turtle.select(3);
test.eq(true, turtle.unequipModule(name), 'take it out');
test.eq('cc_polyglot:tank', turtle.getItemDetail(3)?.name);
turtle.equipModule();
let again = findTank();
test.assert(again !== undefined, 'a turtle_module device again');
test.eq('minecraft:water 1000', fluid(again), 'the water came back');

export {};
