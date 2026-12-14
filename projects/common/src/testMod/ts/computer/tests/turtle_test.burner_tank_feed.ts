// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// An equipped tank and the turtle's burner (#118): `tank.burn` lights fluid as one flame, `tank.feedBurner` feeds it a
// millibucket at a time until the turtle is full, and only one flame burns at a time.
// The gametest sets the burn rate to 100 FE per tick and the capacity to 3000 FE.
// Slots at the start: 0 a tank, 1 and 2 a lava bucket, 3 a coal.
import peripheral from 'peripheral';
import system from 'system';
import systemPromises from 'system/promises';
import turtle from 'turtle';

type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;

/** Run `action` and return the error's code. */
function errorCode(action: () => unknown): unknown {
    try {
        action();
    } catch (e) {
        return (e as { code?: unknown }).code;
    }
    return 'no error';
}

/** Wait (letting listeners run) until `done` holds, a tick at a time (the gametest server runs faster than real time). */
async function until(what: string, done: () => boolean): Promise<void> {
    for (let i = 0; i < 100; i++) {
        if (done()) return;
        await systemPromises.sleep(1);
    }
    let b = turtle.getBurner();
    throw new Error(`timed out waiting until ${what}: energy ${turtle.getEnergy()} / ${turtle.getEnergyCapacity()}, burning ${b.burning}, feeding ${b.feeding}, left ${b.energyLeft}, events ${JSON.stringify(burnt)}`);
}

function lava(tank: Tank): number {
    return [...tank.tanks().values()].find((t) => t.name === 'minecraft:lava')?.amount ?? 0;
}

const burnt: unknown[][] = [];
system.on('turtle_burnt', (...args) => void burnt.push(args));

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the tank');
let [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage')) as Tank[];
test.assert(tank !== undefined, 'a turtle_equipment device with a fluid_storage');
test.eq(1000, tank.drain(1));
test.eq(1000, tank.drain(2));

// One flame of 10 mB (100 FE each), drained at once.
test.eq(10, tank.burn(10), 'light 10 mB');
test.eq(1990, lava(tank));
let burner = turtle.getBurner();
test.eq('minecraft:lava', burner.fuel);
test.eq('left', burner.source);
test.assert(burner.energyLeft > 0 && burner.energyLeft <= 1000, `energy left ${burner.energyLeft}`);
test.eq('ERR_TURTLE_BUSY', errorCode(() => tank.burn(10)), 'one flame at a time');
test.eq('ERR_TURTLE_BUSY', errorCode(() => tank.feedBurner(true)), 'no feed while a flame burns');
await until('the flame is out', () => !turtle.getBurner().burning);
test.eq(1000, turtle.getEnergy(), 'the flame gave its energy');

// Feeding: a millibucket at a time, until the turtle is full; it pauses there.
tank.feedBurner(true);
test.eq(true, turtle.getBurner().feeding);
turtle.select(3);
test.eq(1, turtle.fillBurner(1), 'coal into the burner');
test.eq('ERR_TURTLE_BUSY', errorCode(() => turtle.burn()), 'a feeding tank keeps the burner busy');
await until('the turtle is full', () => turtle.getEnergy() >= turtle.getEnergyCapacity());
await systemPromises.sleep(5);
test.eq(3000, turtle.getEnergy());
test.eq(1970, lava(tank), 'the feed paused once the turtle was full');

// Stopping the feed puts the flame out; then the coal may burn.
tank.feedBurner(false);
test.eq(false, turtle.getBurner().feeding);
test.eq(8000, turtle.burn(), 'the coal lights once the feed stopped');
await until('both flames reported', () => burnt.length >= 2);
test.eq(JSON.stringify([['minecraft:lava', 1000, 'left'], ['minecraft:lava', 2000, 'left']]), JSON.stringify(burnt));

export {};
