// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Tanks equipped on a turtle, reached from outside (#120): their turtle_equipment devices set the fill and drain rate of
// each side, and move fluid to and from the block on a side. Turtle_Test.Tank_fluid_exchange then fills and drains the
// tanks through the turtle's sides and with a bucket.
// In front: a tank block holding 3000 mB of water. Slots at the start: 1 and 2 an empty tank.
import peripheral from 'peripheral';
import turtle from 'turtle';

type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras & EquipmentFluidExchange>;

function tanks(): Tank[] {
    return peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage')) as Tank[];
}

/** Run `action` and return the error's message. */
function errorMessage(action: () => unknown): unknown {
    try {
        action();
    } catch (e) {
        return (e as Error).message;
    }
    return 'no error';
}

turtle.select(1);
test.eq(true, turtle.equipLeft(), 'equip the left tank');
let [left] = tanks();
test.assert(left !== undefined, 'the left tank is a turtle_equipment device');
turtle.select(2);
test.eq(true, turtle.equipRight(), 'equip the right tank');
let right = tanks().find((d) => d.id !== left.id)!;
test.assert(right !== undefined, 'the right tank is a turtle_equipment device');

// The defaults: every side fills (as fast as the server allows), none drains.
test.eq(1000, left.getMaxFillRate());
test.eq(1000, left.getMaxDrainRate());
test.assert(left.getFillRate('front') >= left.getMaxFillRate(), 'the front fills by default');
test.eq(0, left.getDrainRate('front'), 'no side drains by default');

// At once with the block in front, capped by the server's maximum.
test.eq(1000, left.absorbFluid('front', 2000), 'absorb at most the maximum fill rate');
test.eq(0, left.absorbFluid('front', undefined, 'minecraft:lava'), 'no lava in front');
test.eq('Unknown fluid minecraft:nothing', errorMessage(() => left.absorbFluid('front', 1, 'minecraft:nothing')));
test.eq(300, left.transferFluid('front', 300), 'give some back');
test.eq(0, right.transferFluid('front'), 'the right tank is empty');
test.eq(700, left.tanks().values().next().value?.amount);

// The rates the Kotlin side checks.
left.setDrainRate('top', 250);
test.eq(250, left.getDrainRate('top'));
test.eq(0, right.getDrainRate('top'), 'rates are per tank');
right.setFillRate('front', 0);
left.setFillRate('bottom', 0);
test.eq(0, left.getFillRate('bottom'));
test.eq('Rate must be 0 or more', errorMessage(() => left.setDrainRate('back', -1)));

export {};
