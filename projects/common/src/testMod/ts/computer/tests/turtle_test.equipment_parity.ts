// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// An equipped item is addressed and behaves like its placed counterpart (#104): the same steps against the placed block
// and the equipped item give the same types and results. Other devices name the equipped item as they name a block.
// Around the turtle: a chest in front (slot 0 20 dirt, slot 1 a shulker box), a shulker box behind, a tank above, a
// cctest:storage_test below (empty). Turtle slots: 0 a white shulker box, 1 a tank, 2 a lava bucket, 3 an empty
// cctest:battery; 2000 fuel.
import peripheral from 'peripheral';
import turtle from 'turtle';

type Box = Device<IPeripheral & AbstractInventoryMethods>;
type Tank = Device<IPeripheral & AbstractFluidMethods & Partial<EquipmentTankExtras>>;
type Energy = Device<IPeripheral & AbstractEnergyMethods & Partial<EquipmentEnergyExtras>>;

function equipped<T>(type: string): T {
    let [device] = peripheral.find('turtle_equipment', (d) => d.types.includes(type));
    test.assert(device !== undefined, `an equipped ${type}`);
    return device as unknown as T;
}

function placed<T>(type: string): T {
    let [device] = peripheral.find(type, (d) => !d.types.includes('turtle_equipment'));
    test.assert(device !== undefined, `a placed ${type}`);
    return device as unknown as T;
}

/** The device's types without the carrier's, the primary type first. */
function types(device: Device): string {
    let [first, ...rest] = device.types.filter((t) => t !== 'turtle_equipment');
    return [first, ...rest.sort()].join(' ');
}

/** The names of the device's methods. */
function methods(device: Device): string[] {
    let members = device as unknown as Record<string, unknown>;
    return Object.keys(members).filter((k) => typeof members[k] === 'function').sort();
}

/** The message a call fails with, or "ok". */
function failure(call: () => unknown): string {
    try {
        call();
        return 'ok';
    } catch (e) {
        return (e as Error).message;
    }
}

/** Every method of the placed device is there on the equipped one (which may add its carrier's). */
function sameMethods(block: Device, item: Device): void {
    let theirs = methods(item);
    for (let name of methods(block)) test.assert(theirs.includes(name), `the equipped ${block.types[0]} has ${name}`);
}

let chest = placed<Box>('minecraft:chest');
let storage = placed<Tank & Energy>('cctest:storage_test');

// Items: the placed box and the white box equipped on the left.
turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the white shulker box');
turtle.select(1);
test.eq(true, turtle.equipRight(), 'equip the tank');

function boxSteps(box: Box): string {
    let list = () => [...box.list()].map(([slot, item]) => `${slot}:${item.name}:${item.count}`).join(' ');
    return [
        `types ${types(box)}`,
        `size ${box.size()}`,
        `dirt in ${chest.pushItems(box.id, 0, 5)}`,
        `shulker in ${chest.pushItems(box.id, 1)}`,
        `list ${list()}`,
        `detail ${box.getItemDetail(0)?.name} ${box.getItemDetail(0)?.count}`,
        `limit ${box.getItemLimit(0)}`,
        `out ${box.pushItems(chest.id, 0, 2)}`,
        `list ${list()}`,
        `missing ${failure(() => box.pushItems('nothing', 0))}`,
        `range ${failure(() => box.pushItems(chest.id, 27))}`,
    ].join('\n');
}

let placedBox = placed<Box>('minecraft:shulker_box');
let equippedBox = equipped<Box>('inventory');
test.eq(boxSteps(placedBox), boxSteps(equippedBox), 'the box placed and equipped');
sameMethods(placedBox, equippedBox);
test.eq(0, turtle.getItemCount(0) + turtle.getItemCount(4), "the chest's pushes went into the box, not the turtle");

// Fluids: the placed tank and the tank equipped on the right, filled from the storage block.
let equippedTank = equipped<Tank>('fluid_storage');
test.eq(1000, equippedTank.drain!(2), 'fill the equipped tank from the lava bucket');
test.eq(1000, equippedTank.pushFluid(storage.id), 'move the lava into the storage block');

function tankSteps(tank: Tank): string {
    let tanks = () => [...tank.tanks()].map(([i, t]) => `${i}:${t.name}:${t.amount}`).join(' ');
    return [
        `types ${types(tank)}`,
        `capacity ${tank.getCapacity()}`,
        `in ${storage.pushFluid(tank.id, 300)}`,
        `tanks ${tanks()}`,
        `getTanks ${JSON.stringify(tank.getTanks())}`,
        `limits ${JSON.stringify(tank.getFluidLimits('minecraft:lava'))} ${JSON.stringify(tank.getFluidLimits())}`,
        `out ${tank.pushFluid(storage.id, 100)}`,
        `water ${tank.pullFluid(storage.id, 100, 'minecraft:water')}`,
        `tanks ${tanks()}`,
        `missing ${failure(() => tank.pushFluid('nothing'))}`,
        `not a tank ${failure(() => tank.pushFluid(chest.id))}`,
        `zero ${failure(() => tank.pushFluid(storage.id, 0))}`,
    ].join('\n');
}

let placedTank = placed<Tank>('cc_polyglot:tank');
test.eq(tankSteps(placedTank), tankSteps(equippedTank), 'the tank placed and equipped');
sameMethods(placedTank, equippedTank);

// Energy: the storage block's energy and a battery (different types, the same methods and results).
turtle.select(4);
test.eq(true, turtle.equipLeft(), 'unequip the box into slot 4');
turtle.select(3);
test.eq(true, turtle.equipLeft(), 'equip the battery');
let battery = equipped<Energy>('energy_storage');
test.eq(1000, battery.pullEnergyFromTurtle!(1000), 'charge the battery');
test.eq(500, battery.pushEnergy(storage.id, 500), 'give the storage block the same energy');

function energySteps(energy: Energy): string {
    return [
        `capacity ${energy.getEnergyCapacity()}`,
        `energy ${energy.getEnergy()}`,
        `limits ${JSON.stringify(energy.getEnergyLimits())}`,
        `missing ${failure(() => energy.pushEnergy('nothing'))}`,
        `not energy ${failure(() => energy.pushEnergy(chest.id))}`,
        `zero ${failure(() => energy.pushEnergy(storage.id, 0))}`,
    ].join('\n');
}

test.eq(energySteps(storage), energySteps(battery), 'the storage block and the battery');
for (let name of ['getEnergy', 'getEnergyCapacity', 'getEnergyLimits', 'pushEnergy', 'pullEnergy']) {
    test.assert(methods(battery).includes(name), `the battery has ${name}`);
}
test.eq(100, storage.pushEnergy(battery.id, 100), 'the storage block names the battery');
test.eq(600, battery.getEnergy());
test.eq(1000, turtle.getEnergy(), "the push went into the battery, not the turtle's fuel");
