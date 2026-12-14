// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel from energy items in the inventory: each discharges into the turtle in the burner and goes back into its
// slot (or a free one); the sides stay as they are. `energy` prints the level. turtle.isTool tells tools apart.
// The turtle starts with 5000 fuel; slot 0 holds an empty cctest:battery, slot 1 two empty cctest:energy_cells,
// slot 2 a diamond pickaxe, slot 3 a wireless modem.
import { spawnSync } from 'child_process';
import peripheral from 'peripheral';
import turtle from 'turtle';

type Battery = Device<IPeripheral & AbstractEnergyMethods & EquipmentEnergyExtras>;

function run(program: string, ...args: string[]) {
    let result = spawnSync('/rom/bin/turtle/' + program, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

/** Equip slot `slot`'s item on the left, charge it with `energy` from the turtle, take it off into slot `into`. */
function charge(slot: number, energy: number, into: number): void {
    turtle.select(slot);
    test.eq(true, turtle.equipLeft(), `equip slot ${slot}`);
    let [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage')) as Battery[];
    test.assert(battery !== undefined, 'an energy_storage device');
    test.eq(energy, battery.pullEnergyFromTurtle(energy), 'charge it');
    turtle.select(into);
    test.eq(true, turtle.equipLeft(), `take it off into slot ${into}`);
}

function stored(slot: number): number | undefined {
    return turtle.getItemDetail(slot, true)?.energy?.stored;
}

let capacity = turtle.getEnergyCapacity();
test.eq(10000, turtle.getItemDetail(0, true)?.energy?.capacity, 'the battery shows its energy in its details');
test.eq(0, stored(0));
test.eq(undefined, turtle.getItemDetail(2, true)?.energy, 'a pickaxe holds no energy');
test.eq(true, turtle.isTool(2), 'a pickaxe is a tool');
test.eq(false, turtle.isTool(0), 'a battery is equipment');
test.eq(false, turtle.isTool(3), 'a modem is a peripheral');
test.eq(false, turtle.isTool(4), 'an empty slot');

// getItemDetail without `true` has all but the components and the tooltip; with it, the tooltip as with F3 + H.
let pickaxe = turtle.getItemDetail(2)!;
test.eq('Diamond Pickaxe', pickaxe.displayName);
test.assert(pickaxe.attributes?.some((a) => a.attribute === 'minecraft:generic.attack_damage') === true, 'attributes');
test.assert(pickaxe.componentCount > 0, 'componentCount');
test.eq(undefined, pickaxe.tooltip, 'no tooltip without detailed');
let tooltip = turtle.getItemDetail(2, true)?.tooltip ?? [];
test.eq('Diamond Pickaxe', tooltip[0], tooltip.join('|'));
test.assert(tooltip.includes('minecraft:diamond_pickaxe'), tooltip.join('|'));
test.assert(tooltip.some((line) => line.includes('Attack Damage')), tooltip.join('|'));
test.log(tooltip.join('|'));

// The battery goes into the burner and comes back into slot 0, with `refuel` on the selected slot and with --slot.
charge(0, 1000, 0);
test.eq(4000, turtle.getEnergy());
turtle.select(0);
let selected = run('refuel');
test.eq(0, selected.status, selected.err);
test.eq(`Charged 1000 from slot 0; energy is 5000 / ${capacity}\n`, selected.out);
charge(0, 1500, 0);
test.eq(3500, turtle.getEnergy());
test.eq(1500, stored(0));
turtle.select(4);
// A count stops it once that much came in; the burner moves up to the turtle's charge rate (2000 FE/t) in a tick.
let slot = run('refuel', '--slot', '0', '1000');
test.eq(0, slot.status, slot.err);
test.eq(`Charged 1500 from slot 0; energy is 5000 / ${capacity}\n`, slot.out);
test.eq('cctest:battery', turtle.getItemDetail(0)?.name, 'the battery is back in slot 0');
test.eq(null, turtle.getBurner().item, 'the burner is empty again');
test.eq('off', turtle.getBurner().mode, 'and off');
test.eq(0, stored(0), 'and empty');
test.eq(null, turtle.getEquippedLeft(), 'the side is free again');
test.eq(4, turtle.getSelectedSlot(), 'the selected slot is kept');

// Slot 0 holds no fuel and an empty battery.
let empty = run('refuel', '-s', '0');
test.eq(1, empty.status);
test.eq('refuel: slot 0: cctest:battery is empty\n', empty.err);

// A stack of two charged cells, and both sides taken: the cells discharge in the burner, one at a time.
charge(1, 300, 5);
charge(1, 300, 1);
turtle.select(5);
test.eq(1, turtle.transferTo(1), 'the charged cells stack');
test.eq(2, turtle.getItemCount(1));
turtle.select(2);
test.eq(true, turtle.equipLeft(), 'the pickaxe on the left');
turtle.select(3);
test.eq(true, turtle.equipRight(), 'the modem on the right');
test.eq(true, turtle.isTool('left'), 'the pickaxe is a tool');
test.eq(false, turtle.isTool('right'), 'the modem is not');
test.eq(4400, turtle.getEnergy());

let auto = run('refuel', 'all');
test.eq(0, auto.status, auto.err);
test.eq(`Refuelled with 600 from energy items; energy is 5000 / ${capacity}\n`, auto.out);
test.eq('minecraft:diamond_pickaxe', turtle.getEquippedLeft()?.name, 'the pickaxe stayed');
test.eq('cc_polyglot:wireless_modem_normal', turtle.getEquippedRight()?.name, 'the modem is back');
let cells = 0;
for (let s = 0; s < 16; s++) {
    let item = turtle.getItemDetail(s, true);
    if (item?.name !== 'cctest:energy_cell') continue;
    cells += item.count;
    test.eq(0, item.energy?.stored, `the cells in slot ${s} are empty`);
}
test.eq(2, cells, 'both cells are back');

let nothing = run('refuel', 'all');
test.eq(1, nothing.status);
test.eq('refuel: nothing to refuel from (no fuel, energy items, batteries or tanks)\n', nothing.err);

// energy
let perMove = turtle.getEnergyPerMovement();
let shown = run('energy');
test.eq(0, shown.status, shown.err);
test.eq(`Energy: 5000 / ${capacity} (${Math.floor(500000 / capacity)} %)\nMoves: ${Math.floor(5000 / perMove)} (${perMove} each)\n`, shown.out);
let json = run('energy', '--json');
test.eq(0, json.status, json.err);
test.eq(JSON.stringify({ energy: 5000, capacity, perMove, moves: Math.floor(5000 / perMove), needed: true }) + '\n', json.out);

export {};
