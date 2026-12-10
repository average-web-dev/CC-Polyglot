// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel — burn fuel items from the turtle's inventory and print the energy level:
//
//   refuel                 one item from the selected slot
//   refuel <count>         up to <count> items from the selected slot
//   refuel all             every slot, until the turtle is full
//   refuel --until <level> every slot, until the turtle holds at least <level> (stops when no fuel is left)
//   refuel --tank [<mB>]   fluid (lava) from the equipped tanks instead of items, until full or --until
//   refuel --battery [<n>] energy from the equipped batteries instead of items, until full or --until

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail, parseCount, requireTurtle } from '/rom/lang/js/lib/internal/program';
import { SLOTS } from '/rom/lang/js/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'refuel',
    description: 'Burn fuel items from the inventory and print the energy level: one item from the selected slot, '
        + '<count> of them, `all` (every slot until full) or --until a level. With --tank, burn fluid from the '
        + 'equipped tanks instead (<count> in millibuckets); with --battery, charge from the equipped batteries '
        + '(<count> in energy).',
    options: {
        until: { type: 'integer', min: 1, placeholder: 'level', description: 'Burn from every slot until this level' },
        tank: { short: 't', description: 'Burn fluid (lava) from the equipped tanks instead of items' },
        battery: { short: 'b', description: 'Charge from the equipped batteries instead of burning items' },
    },
    positionals: [{ name: 'amount', placeholder: 'count | all' }],
    examples: ['refuel', 'refuel 8', 'refuel all', 'refuel --until 1000', 'refuel --tank', 'refuel -t 500', 'refuel --battery'],
});

/**
 * Burn fluid from the equipped tanks, at most `limit` mB, until the turtle holds `target`; returns how much was burnt,
 * or undefined after a failure.
 */
function burnTanks(turtle: TurtleModule, limit: number | undefined, target: number): number | undefined {
    let tanks = equipped<AbstractFluidMethods & EquipmentTankExtras>('fluid_storage');
    if (tanks.length === 0) return void fail('refuel', 'no tank equipped');
    let burnt = 0;
    let notFuel: string | undefined;
    for (let tank of tanks) {
        let fluid = Object.values(tank.tanks())[0];
        if (fluid === undefined) continue;
        let left = (): number | undefined => (limit === undefined ? undefined : limit - burnt);
        if (left() === 0 || turtle.getEnergy() >= target) break;
        try {
            // One millibucket first tells the energy per millibucket, so that only what the level needs is burnt.
            let before = turtle.getEnergy();
            let first = tank.refuel(1);
            burnt += first;
            let perMb = turtle.getEnergy() - before;
            if (first === 0 || perMb <= 0 || turtle.getEnergy() >= target) continue;
            let needed = Math.ceil((target - turtle.getEnergy()) / perMb);
            let rest = left();
            burnt += tank.refuel(rest === undefined ? needed : Math.min(needed, rest));
        } catch (e) {
            if ((e as { code?: unknown }).code !== 'ERR_TURTLE_NOT_FUEL') throw e;
            notFuel = fluid.name;
        }
    }
    if (burnt === 0 && turtle.getEnergy() < target) {
        return void fail('refuel', notFuel === undefined ? 'the tanks are empty' : `${notFuel} is not a fuel`);
    }
    return burnt;
}

/**
 * Charge the turtle from the equipped batteries, at most `limit`, until it holds `target`; returns how much was
 * moved, or undefined after a failure.
 */
function chargeFromBatteries(turtle: TurtleModule, limit: number | undefined, target: number): number | undefined {
    let batteries = equipped<AbstractEnergyMethods & EquipmentEnergyExtras>('energy_storage');
    if (batteries.length === 0) return void fail('refuel', 'no battery equipped');
    let moved = 0;
    for (let battery of batteries) {
        let wanted = target - turtle.getEnergy();
        if (limit !== undefined) wanted = Math.min(wanted, limit - moved);
        if (wanted <= 0) break;
        moved += battery.pushEnergyToTurtle(wanted);
    }
    if (moved === 0 && turtle.getEnergy() < target) return void fail('refuel', 'the batteries are empty');
    return moved;
}

/** The items equipped on the turtle that hold `type` (`fluid_storage`, `energy_storage`). */
function equipped<T>(type: string): (Device & T)[] {
    return peripheral.find('turtle_equipment', (device) => device.types.includes(type)) as unknown as (Device & T)[];
}

/** Burn up to `limit` items of `slot`; returns how many went. */
function burn(turtle: TurtleModule, slot: number, limit: number | undefined): number {
    if (turtle.getItemCount(slot) === 0) return 0;
    turtle.select(slot);
    if (!turtle.refuel(0).success) return 0;
    let before = turtle.getItemCount(slot);
    turtle.refuel(limit);
    return before - turtle.getItemCount(slot);
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let amount = args.positionals.amount;
    let until = args.get('until');
    let all = amount === 'all';
    let count = all || amount === undefined ? undefined : parseCount(amount);
    if (!all && amount !== undefined && count === undefined) return command.fail(`${amount}: Not a count`);
    let turtle = requireTurtle('refuel');
    if (turtle === undefined) return;
    if (!turtle.isEnergyNeeded()) return void console.log('Turtle does not need fuel');
    let capacity = turtle.getEnergyCapacity();
    if (until !== undefined && until > capacity) return fail('refuel', `${until}: More than the capacity (${capacity})`);

    let target = until ?? capacity;
    if (args.get('tank') && args.get('battery')) return command.fail('--tank and --battery cannot be used together');
    if (args.get('battery')) {
        let moved = chargeFromBatteries(turtle, count, target);
        if (moved === undefined) return;
        let level = turtle.getEnergy();
        if (until !== undefined && level < until) return fail('refuel', `out of energy at ${level}, wanted ${until}`);
        return void console.log(`Charged ${moved} from the batteries; fuel level is ${level} / ${capacity}`);
    }
    if (args.get('tank')) {
        let burnt = burnTanks(turtle, count, target);
        if (burnt === undefined) return;
        let level = turtle.getEnergy();
        if (until !== undefined && level < until) return fail('refuel', `out of fuel at ${level}, wanted ${until}`);
        return void console.log(`Refuelled with ${burnt} mB; fuel level is ${level} / ${capacity}`);
    }

    let selected = turtle.getSelectedSlot();
    let items = 0;
    try {
        if (!all && until === undefined) {
            if (turtle.getItemCount(selected) === 0) return fail('refuel', `slot ${selected} is empty`);
            items = burn(turtle, selected, count ?? 1);
            if (items === 0) {
                if (turtle.getEnergy() >= capacity) return void console.log(`Fuel level is ${turtle.getEnergy()} (full)`);
                return fail('refuel', `slot ${selected} holds no fuel`);
            }
        } else {
            for (let slot = 1; slot <= SLOTS && turtle.getEnergy() < target; slot++) {
                if (until === undefined) {
                    items += burn(turtle, slot, undefined);
                    continue;
                }
                // One item at a time, so that only what is needed for the level is burnt.
                while (turtle.getEnergy() < target) {
                    let burnt = burn(turtle, slot, 1);
                    if (burnt === 0) break;
                    items += burnt;
                }
            }
            if (items === 0 && turtle.getEnergy() < target) return fail('refuel', 'no fuel in the inventory');
        }
    } finally {
        turtle.select(selected);
    }
    let level = turtle.getEnergy();
    if (until !== undefined && level < until) {
        fail('refuel', `out of fuel items at ${level}, wanted ${until}`);
        return;
    }
    console.log(`Refuelled with ${items} item${items === 1 ? '' : 's'}; fuel level is ${level} / ${capacity}`);
}
