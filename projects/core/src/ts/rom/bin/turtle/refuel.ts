// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel — refuel the turtle and print the energy level:
//
//   refuel                  one fuel item from the selected slot, or (an energy item there) its energy until full
//   refuel <count>          up to <count> fuel items (or that much energy, for an energy item) from the selected slot
//   refuel --slot <n> [<count>]  the same from slot <n>
//   refuel all              fuel items, energy items in the inventory, equipped batteries, equipped tanks, until full
//   refuel --until <level>  the same, until the turtle holds at least <level>
//   refuel --tank [<mB>]    only fluid (lava) from the equipped tanks, until full or --until
//   refuel --battery [<n>]  only energy from the equipped batteries, until full or --until

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail, parseCount, requireTurtle } from '/rom/lib/internal/program';
import { EquipError, SIDES, waitForDevice, withEquipped } from '/rom/lib/internal/turtle_equip';
import { SLOTS, isFuel } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'refuel',
    description: 'Refuel the turtle and print the energy level: one fuel item from the selected slot (or --slot), or '
        + '<count> of them; an energy item there (a battery) is equipped for a moment and gives its energy (up to '
        + '<count>). `all` or --until a level take, in this order, fuel items, energy items in the inventory, equipped '
        + 'batteries and equipped tanks, until full or the level is reached; energy tools are left alone. --tank and '
        + '--battery take from that source only (<count> in millibuckets or energy).',
    options: {
        until: { type: 'integer', min: 1, placeholder: 'level', description: 'Refuel from everything until this level' },
        slot: { short: 's', type: 'integer', min: 0, max: SLOTS - 1, placeholder: 'n', description: 'Take from this slot only (0-15)' },
        tank: { short: 't', description: 'Burn fluid (lava) from the equipped tanks only' },
        battery: { short: 'b', description: 'Charge from the equipped batteries only' },
    },
    positionals: [{ name: 'amount', placeholder: 'count | all' }],
    examples: ['refuel', 'refuel 8', 'refuel -s 3', 'refuel all', 'refuel --until 1000', 'refuel --tank', 'refuel -t 500', 'refuel --battery'],
});

type Battery = Device & AbstractEnergyMethods & EquipmentEnergyExtras;

/** The items equipped on the turtle that hold `type` (`fluid_storage`, `energy_storage`); without tools if `noTools`. */
function equipped<T>(turtle: TurtleModule, type: string, noTools = false): (Device & T)[] {
    let devices: (Device & T)[] = [];
    for (let side of SIDES) {
        if (noTools && turtle.isTool(side)) continue;
        let device = peripheral.wrap(side);
        if (device?.types.includes('turtle_equipment') && device.types.includes(type)) devices.push(device as unknown as Device & T);
    }
    return devices;
}

/** How much more is wanted: up to `target`, at most what is left of `limit` after `done`. */
function wanted(turtle: TurtleModule, target: number, limit: number | undefined, done: number): number {
    let want = target - turtle.getEnergy();
    return limit === undefined ? want : Math.min(want, limit - done);
}

/**
 * Burn fluid from the equipped tanks, at most `limit` mB, until the turtle holds `target`. Returns how much was burnt
 * and the last fluid that is no fuel.
 */
function burnTanks(turtle: TurtleModule, limit: number | undefined, target: number): { burnt: number; notFuel?: string } {
    let burnt = 0;
    let notFuel: string | undefined;
    for (let tank of equipped<AbstractFluidMethods & EquipmentTankExtras>(turtle, 'fluid_storage')) {
        let fluid = tank.tanks().values().next().value;
        if (fluid === undefined) continue;
        if (wanted(turtle, target, limit, burnt) <= 0) break;
        try {
            // One millibucket first tells the energy per millibucket, so that only what the level needs is burnt.
            let before = turtle.getEnergy();
            let first = tank.refuel(1);
            burnt += first;
            let perMb = turtle.getEnergy() - before;
            if (first === 0 || perMb <= 0 || turtle.getEnergy() >= target) continue;
            let needed = Math.ceil((target - turtle.getEnergy()) / perMb);
            burnt += tank.refuel(limit === undefined ? needed : Math.min(needed, limit - burnt));
        } catch (e) {
            if ((e as { code?: unknown }).code !== 'ERR_TURTLE_NOT_FUEL') throw e;
            notFuel = fluid.name;
        }
    }
    return { burnt, ...(notFuel === undefined ? {} : { notFuel }) };
}

/**
 * Charge the turtle from the equipped batteries (not energy tools if `noTools`), at most `limit`, until it holds
 * `target`; returns how much moved.
 */
/** Charge from one battery until `want` moved or it gives nothing more: each call moves at most the turtle's charge rate. */
function drain(battery: EquipmentEnergyExtras, want: number): number {
    let moved = 0;
    while (moved < want) {
        let step = battery.pushEnergyToTurtle(want - moved);
        if (step <= 0) break;
        moved += step;
    }
    return moved;
}

function chargeFromBatteries(turtle: TurtleModule, limit: number | undefined, target: number, noTools = false): number {
    let moved = 0;
    for (let battery of equipped<AbstractEnergyMethods & EquipmentEnergyExtras>(turtle, 'energy_storage', noTools)) {
        let want = wanted(turtle, target, limit, moved);
        if (want <= 0) break;
        moved += drain(battery, want);
    }
    return moved;
}

/** The energy an item in `slot` stores, or undefined if it holds no energy (or is a fuel). */
function storedEnergy(turtle: TurtleModule, slot: number): number | undefined {
    if (turtle.getItemCount(slot) === 0) return undefined;
    return turtle.getItemDetail(slot)?.energy?.stored;
}

/**
 * Equip the energy item of `slot` for a moment and charge the turtle from it, at most `limit`, until it holds
 * `target`; it goes back into its slot. Returns how much moved. Throws an `EquipError` if it cannot be equipped.
 */
function chargeFromItem(turtle: TurtleModule, slot: number, limit: number | undefined, target: number): number {
    let name = turtle.getItemDetail(slot)!.name;
    return withEquipped(turtle, slot, (side) => {
        let battery = waitForDevice(side, (device) =>
            device.types.includes('turtle_equipment') && device.types.includes('energy_storage') ? device as unknown as Battery : undefined);
        if (battery === undefined) throw new EquipError(`${name} gives no energy when equipped`);
        let want = wanted(turtle, target, limit, 0);
        return want > 0 ? drain(battery, want) : 0;
    });
}

/** Charge from the energy items of `slot` (a stack one by one), at most `limit`, until `target`; how much moved. */
function chargeFromSlot(turtle: TurtleModule, slot: number, limit: number | undefined, target: number): number {
    let moved = 0;
    while ((storedEnergy(turtle, slot) ?? 0) > 0 && wanted(turtle, target, limit, moved) > 0) {
        let charged = chargeFromItem(turtle, slot, limit === undefined ? undefined : limit - moved, target);
        if (charged === 0) break;
        moved += charged;
    }
    return moved;
}

/** Burn up to `limit` items of `slot` (one at a time when only `target` is wanted); returns how many went. */
function burn(turtle: TurtleModule, slot: number, limit: number | undefined, target: number, capacity: number): number {
    if (turtle.getItemCount(slot) === 0) return 0;
    turtle.select(slot);
    if (!isFuel(turtle)) return 0;
    let burnt = 0;
    // Up to the capacity the turtle stops by itself; below it, one item at a time so that only what is needed burns.
    let step = target >= capacity ? limit : 1;
    while (turtle.getItemCount(slot) > 0 && turtle.getEnergy() < target && (limit === undefined || burnt < limit)) {
        let before = turtle.getItemCount(slot);
        turtle.refuel(step === undefined ? undefined : Math.min(step, limit === undefined ? step : limit - burnt));
        let went = before - turtle.getItemCount(slot);
        if (went === 0) break;
        burnt += went;
    }
    return burnt;
}

function plural(n: number, word: string): string {
    return `${n} ${word}${n === 1 ? '' : 's'}`;
}

function list(parts: string[]): string {
    return parts.length <= 1 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let amount = args.positionals.amount;
    let until = args.get('until');
    let slot = args.get('slot');
    let all = amount === 'all';
    let count = all || amount === undefined ? undefined : parseCount(amount);
    if (!all && amount !== undefined && count === undefined) return command.fail(`${amount}: Not a count`);
    if (args.get('tank') && args.get('battery')) return command.fail('--tank and --battery cannot be used together');
    if (all && slot !== undefined) return command.fail('all and --slot cannot be used together');
    let turtle = requireTurtle('refuel');
    if (turtle === undefined) return;
    let capacity = turtle.getEnergyCapacity();
    if (until !== undefined && until > capacity) return fail('refuel', `${until}: More than the capacity (${capacity})`);
    let target = until ?? capacity;
    let level = () => `fuel level is ${turtle.getEnergy()} / ${capacity}`;
    let short = (what: string) => fail('refuel', `out of ${what} at ${turtle.getEnergy()}, wanted ${until}`);

    if (args.get('battery')) {
        if (equipped(turtle, 'energy_storage').length === 0) return fail('refuel', 'no battery equipped');
        let moved = chargeFromBatteries(turtle, count, target);
        if (moved === 0 && turtle.getEnergy() < target) return fail('refuel', 'the batteries are empty');
        if (until !== undefined && turtle.getEnergy() < until) return short('energy');
        return void console.log(`Charged ${moved} from the batteries; ${level()}`);
    }
    if (args.get('tank')) {
        if (equipped(turtle, 'fluid_storage').length === 0) return fail('refuel', 'no tank equipped');
        let { burnt, notFuel } = burnTanks(turtle, count, target);
        if (burnt === 0 && turtle.getEnergy() < target) {
            return fail('refuel', notFuel === undefined ? 'the tanks are empty' : `${notFuel} is not a fuel`);
        }
        if (until !== undefined && turtle.getEnergy() < until) return short('fuel');
        return void console.log(`Refuelled with ${burnt} mB; ${level()}`);
    }

    let selected = turtle.getSelectedSlot();
    try {
        if (!all && (until === undefined || count !== undefined || slot !== undefined)) {
            return fromSlot(turtle, slot ?? selected, count, target, capacity);
        }

        if (turtle.getEnergy() >= target) return void console.log(`Fuel level is ${turtle.getEnergy()} (${until === undefined ? 'full' : 'reached'})`);
        let items = 0;
        for (let s = 0; s < SLOTS && turtle.getEnergy() < target; s++) items += burn(turtle, s, undefined, target, capacity);
        let charged = 0;
        for (let s = 0; s < SLOTS && turtle.getEnergy() < target; s++) {
            // A spare energy tool keeps its charge for when it is equipped.
            if (turtle.getItemCount(s) === 0 || turtle.isTool(s)) continue;
            try {
                charged += chargeFromSlot(turtle, s, undefined, target);
            } catch (e) {
                if (!(e instanceof EquipError)) throw e;
                console.error(`refuel: slot ${s}: ${e.message}`);
            }
        }
        let batteries = turtle.getEnergy() < target ? chargeFromBatteries(turtle, undefined, target, true) : 0;
        let tanks = turtle.getEnergy() < target ? burnTanks(turtle, undefined, target).burnt : 0;

        let parts: string[] = [];
        if (items > 0) parts.push(plural(items, 'item'));
        if (charged > 0) parts.push(`${charged} from energy items`);
        if (batteries > 0) parts.push(`${batteries} from the batteries`);
        if (tanks > 0) parts.push(`${tanks} mB from the tanks`);
        if (parts.length === 0) return fail('refuel', 'nothing to refuel from (no fuel, energy items, batteries or tanks)');
        if (until !== undefined && turtle.getEnergy() < until) return short('fuel');
        console.log(`Refuelled with ${list(parts)}; ${level()}`);
    } catch (e) {
        if (!(e instanceof EquipError)) throw e;
        fail('refuel', e.message);
    } finally {
        turtle.select(selected);
    }
}

/**
 * `refuel [<count>]` / `--slot`: up to `count` (default one) fuel items, or the energy of an energy item (up to `count`,
 * default until `target`) from one slot.
 */
function fromSlot(turtle: TurtleModule, slot: number, count: number | undefined, target: number, capacity: number): void {
    let level = () => `fuel level is ${turtle.getEnergy()} / ${capacity}`;
    if (turtle.getItemCount(slot) === 0) return fail('refuel', `slot ${slot} is empty`);
    turtle.select(slot);
    let full = () => console.log(`Fuel level is ${turtle.getEnergy()} (${target >= capacity ? 'full' : 'reached'})`);
    if (isFuel(turtle)) {
        if (turtle.getEnergy() >= target) return full();
        let items = burn(turtle, slot, count ?? 1, target, capacity);
        return void console.log(`Refuelled with ${plural(items, 'item')}; ${level()}`);
    }
    let stored = storedEnergy(turtle, slot);
    if (stored === undefined) return fail('refuel', `slot ${slot} holds no fuel`);
    if (turtle.getEnergy() >= target) return full();
    if (stored === 0) return fail('refuel', `slot ${slot}: ${turtle.getItemDetail(slot)!.name} is empty`);
    let charged = chargeFromSlot(turtle, slot, count, target);
    console.log(`Charged ${charged} from slot ${slot}; ${level()}`);
}
