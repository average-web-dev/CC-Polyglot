// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The generic fluid_storage and energy_storage devices on both loaders (#81): two test blocks, one with 3000 mB of
// lava and 6000 FE, one empty. Fluids move in any amount of millibuckets, energy between devices.
import peripheral from 'peripheral';

let tanks = peripheral.find('fluid_storage');
test.eq(2, tanks.length, 'two fluid storages');
let full = tanks.find((tank) => Object.keys(tank.tanks()).length > 0);
let empty = tanks.find((tank) => tank !== full);
if (full === undefined || empty === undefined) throw new Error('expected a full and an empty tank');

test.eq('minecraft:lava', full.tanks()[1]?.name);
test.eq(3000, full.tanks()[1]?.amount);
test.eq(0, Object.keys(empty.tanks()).length);

test.eq(1, full.getTanks().length, 'one tank');
test.eq('minecraft:lava', full.getTanks()[0]?.name);
test.eq(4000, full.getTanks()[0]?.capacity);
test.eq(null, empty.getTanks()[0]?.name, 'an empty tank has no fluid');
test.eq(4000, empty.getCapacity());
let limits = full.getFluidLimits();
test.eq('minecraft:lava', limits.fluid);
test.eq(3000, limits.maxExtract);
test.eq(1000, limits.maxInsert, 'room for 1000 mB more lava');
test.eq(0, full.getFluidLimits('minecraft:water').maxInsert, 'no water into a lava tank');
test.eq(null, empty.getFluidLimits().fluid, 'an empty tank names no fluid');
test.eq(4000, empty.getFluidLimits('minecraft:water').maxInsert);

test.eq(1250, full.pushFluid(empty.id, 1250), 'push 1250 mB');
test.eq(1750, full.tanks()[1]?.amount);
test.eq(1250, empty.tanks()[1]?.amount);

test.eq(0, full.pushFluid(empty.id, 100, 'minecraft:water'), 'no water to push');
test.eq(1750, empty.pullFluid(full.id), 'pull the rest');
test.eq(0, Object.keys(full.tanks()).length, 'the first tank is empty');
test.eq(3000, empty.tanks()[1]?.amount);
test.eq(1, full.pullFluid(empty.id, 1, 'minecraft:lava'), 'pull a single mB');

let error: unknown = null;
try {
    full.pushFluid('nowhere');
} catch (e) {
    error = e;
}
test.eq("Target 'nowhere' does not exist", error instanceof Error ? error.message : String(error));

let energies = peripheral.find('energy_storage');
test.eq(2, energies.length, 'two energy storages');
let charged = energies.find((storage) => storage.getEnergy() > 0);
let flat = energies.find((storage) => storage !== charged);
if (charged === undefined || flat === undefined) throw new Error('expected a charged and an empty energy storage');
test.eq(6000, charged.getEnergy());
test.eq(0, flat.getEnergy());
test.eq(10000, charged.getEnergyCapacity());
let energyLimits = charged.getEnergyLimits();
test.eq(true, energyLimits.canInsert);
test.eq(true, energyLimits.canExtract);
test.eq(4000, energyLimits.maxInsert);
test.eq(6000, energyLimits.maxExtract);

test.eq(2500, charged.pushEnergy(flat.id, 2500), 'push 2500 FE');
test.eq(3500, charged.getEnergy());
test.eq(2500, flat.getEnergy());
test.eq(3500, flat.pullEnergy(charged.id), 'pull the rest');
test.eq(0, charged.getEnergy());
test.eq(6000, flat.getEnergy());
test.eq(0, flat.pullEnergy(charged.id), 'nothing left to pull');

error = null;
try {
    flat.pushEnergy(charged.id, 0);
} catch (e) {
    error = e;
}
test.eq('Limit must be > 0', error instanceof Error ? error.message : String(error));
