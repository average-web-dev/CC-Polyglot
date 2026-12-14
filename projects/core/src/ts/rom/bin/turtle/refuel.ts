// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel — burn fuel in the turtle's burner, charge it from energy items, and print the energy level:
//
//   refuel                  one fuel item from the selected slot burns; waits until its energy is in (or an energy
//                           item there discharges into the turtle until it is full)
//   refuel <count>          <count> fuel items, one after another (an energy item: that much energy)
//   refuel --slot <n> [<count>]  the same from slot <n>
//   refuel all              fuel items, energy items in the inventory, equipped batteries, equipped tanks, until full
//   refuel --until <level>  the same, until the turtle holds at least <level>
//   refuel --tank [<mB>]    only fluid (lava) from the equipped tanks, until full or --until
//   refuel --battery [<n>]  only energy from the equipped batteries, until full or --until
//   refuel --no-wait        light one item (or --tank: one burn) and return; the flame goes on
//   refuel --status         what the burner holds and does

import peripheral from 'peripheral';
import system from 'system';
import { defineCommand } from 'util';
import { fail, parseCount, requireTurtle } from '/rom/lib/internal/program';
import { SIDES } from '/rom/lib/internal/turtle_equip';
import { SLOTS, clearBurner, isBurning, isFuel, turtleErrorCode } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'refuel',
    description: 'Burn fuel in the turtle\'s burner and print the energy level: one fuel item from the selected slot '
        + '(or --slot), or <count> of them, one after another; the energy of each comes in over time, and refuel waits '
        + 'for it. An energy item there (a battery) discharges into the turtle in the burner (up to <count>). `all` or '
        + '--until a level take, in this order, fuel items, energy items in the inventory, equipped batteries and '
        + 'equipped tanks, until full or the level is reached; energy tools are left alone. --tank and --battery take '
        + 'from that source only (<count> in millibuckets or energy).',
    options: {
        until: { type: 'integer', min: 1, placeholder: 'level', description: 'Refuel from everything until this level' },
        slot: { short: 's', type: 'integer', min: 0, max: SLOTS - 1, placeholder: 'n', description: 'Take from this slot only (0-15)' },
        tank: { short: 't', description: 'Burn fluid (lava) from the equipped tanks only' },
        battery: { short: 'b', description: 'Charge from the equipped batteries only' },
        'no-wait': { short: 'n', description: 'Light one item (or one burn of a tank) and return at once' },
        status: { description: 'Print what the burner holds and does' },
    },
    positionals: [{ name: 'amount', placeholder: 'count | all' }],
    examples: ['refuel', 'refuel 8', 'refuel -s 3', 'refuel all', 'refuel --until 1000', 'refuel --tank', 'refuel -t 500', 'refuel --battery', 'refuel -n', 'refuel --status'],
});

type Battery = Device & AbstractEnergyMethods & EquipmentEnergyExtras;
type Tank = Device & AbstractFluidMethods & EquipmentTankExtras;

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

/** Wait while a flame burns and the turtle holds less than `target`. */
function waitForFlame(turtle: TurtleModule, target: number): void {
    while (isBurning(turtle) && turtle.getEnergy() < target) system.sleep(1);
}

/**
 * Burn up to `limit` items of `slot`, one after another, until the turtle holds `target`; with `noWait` light one and
 * return. Returns how many were lit.
 */
function burnItems(turtle: TurtleModule, slot: number, limit: number | undefined, target: number, noWait: boolean): number {
    let lit = 0;
    waitForFlame(turtle, noWait ? 0 : target);
    while (turtle.getItemCount(slot) > 0 && turtle.getEnergy() < target && (limit === undefined || lit < limit)) {
        if (isBurning(turtle)) break;
        turtle.select(slot);
        if (!isFuel(turtle)) break;
        // What the burner holds and is no fuel (the bucket of a lava bucket) makes room first.
        if (turtle.getBurner().item !== null && !clearBurner(turtle)) throw new Error('no free slot to empty the burner into');
        turtle.select(slot);
        turtle.fillBurner(1);
        turtle.burn();
        lit++;
        if (noWait) break;
        waitForFlame(turtle, target);
        // A lava bucket leaves its bucket in the burner: back into the slot it came from, if that is empty.
        if (turtle.getBurner().item !== null && turtle.getItemCount(slot) === 0) {
            turtle.select(slot);
            turtle.emptyBurner();
        }
    }
    return lit;
}

/** The energy an item in `slot` stores, or undefined if it holds no energy. */
function storedEnergy(turtle: TurtleModule, slot: number): number | undefined {
    if (turtle.getItemCount(slot) === 0) return undefined;
    return turtle.getItemDetail(slot)?.energy?.stored;
}

/**
 * Discharge the energy item of `slot` into the turtle in the burner until `limit` came in or the turtle holds `target`
 * (checked every tick, so up to the turtle's charge rate more may come in); it goes back into its slot, or a free one.
 * A stack goes one by one. Returns how much moved.
 */
function dischargeSlot(turtle: TurtleModule, slot: number, limit: number | undefined, target: number): number {
    let moved = 0;
    while ((storedEnergy(turtle, slot) ?? 0) > 0 && wanted(turtle, target, limit, moved) > 0) {
        if (!clearBurner(turtle)) throw new Error('no free slot to empty the burner into');
        turtle.select(slot);
        turtle.fillBurner(1);
        let before = turtle.getEnergy();
        turtle.setBurnerMode('discharge');
        try {
            for (;;) {
                system.sleep(1);
                let left = turtle.getBurner().item?.energy?.stored ?? 0;
                if (left <= 0 || wanted(turtle, target, limit, moved + turtle.getEnergy() - before) <= 0) break;
            }
        } finally {
            turtle.setBurnerMode('off');
            // Back into its slot; an emptied item no longer stacks with the full ones left there.
            if (turtle.getItemCount(slot) === 0) {
                turtle.select(slot);
                turtle.emptyBurner();
            } else if (!clearBurner(turtle)) {
                throw new Error('no free slot to empty the burner into');
            }
        }
        let charged = turtle.getEnergy() - before;
        moved += charged;
        if (charged <= 0) break;
    }
    return moved;
}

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

/**
 * Charge the turtle from the equipped batteries (not energy tools if `noTools`), at most `limit`, until it holds
 * `target`; returns how much moved.
 */
function chargeFromBatteries(turtle: TurtleModule, limit: number | undefined, target: number, noTools = false): number {
    let moved = 0;
    for (let battery of equipped<AbstractEnergyMethods & EquipmentEnergyExtras>(turtle, 'energy_storage', noTools)) {
        let want = wanted(turtle, target, limit, moved);
        if (want <= 0) break;
        moved += drain(battery, want);
    }
    return moved;
}

/**
 * Burn fluid from the equipped tanks, at most `limit` mB, until the turtle holds `target` (with `noWait` one burn).
 * Returns how much was burnt and the last fluid that is no fuel.
 */
function burnTanks(turtle: TurtleModule, limit: number | undefined, target: number, noWait: boolean): { burnt: number; notFuel?: string } {
    let burnt = 0;
    let notFuel: string | undefined;
    waitForFlame(turtle, noWait ? 0 : target);
    if (isBurning(turtle)) return { burnt };
    for (let tank of equipped<AbstractFluidMethods & EquipmentTankExtras>(turtle, 'fluid_storage') as Tank[]) {
        let fluid = tank.tanks().values().next().value;
        if (fluid === undefined) continue;
        try {
            while (turtle.getEnergy() < target && (limit === undefined || burnt < limit)) {
                // One millibucket first tells the energy per millibucket, so that only what the level needs burns.
                let before = turtle.getEnergy();
                let first = tank.burn(1);
                if (first === 0) break;
                burnt += first;
                waitForFlame(turtle, target);
                if (turtle.getEnergy() >= target) break;
                let perMb = turtle.getEnergy() - before;
                if (perMb <= 0) break;
                let needed = Math.ceil((target - turtle.getEnergy()) / perMb);
                let mb = limit === undefined ? needed : Math.min(needed, limit - burnt);
                if (mb <= 0) break;
                let drained = tank.burn(mb);
                burnt += drained;
                if (noWait || drained === 0) break;
                waitForFlame(turtle, target);
            }
        } catch (e) {
            if (turtleErrorCode(e) !== 'ERR_TURTLE_NOT_FUEL') throw e;
            notFuel = fluid.name;
        }
        if (noWait && burnt > 0) break;
    }
    return { burnt, ...(notFuel === undefined ? {} : { notFuel }) };
}

function plural(n: number, word: string): string {
    return `${n} ${word}${n === 1 ? '' : 's'}`;
}

function list(parts: string[]): string {
    return parts.length <= 1 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
}

function printStatus(turtle: TurtleModule): void {
    let burner = turtle.getBurner();
    let item = burner.item === null ? 'empty' : `${burner.item.count} × ${burner.item.name}`;
    console.log(`Energy: ${turtle.getEnergy()} / ${turtle.getEnergyCapacity()} FE`);
    console.log(`Burner: ${item}, mode ${burner.mode}`);
    if (burner.burning) {
        let source = burner.source === 'burner' ? '' : ` from the ${burner.source} tank`;
        console.log(`Flame: ${burner.fuel}${source}, ${burner.energyLeft} FE in ${burner.ticksLeft} ticks (${burner.rate} FE/t)`);
    } else {
        console.log(burner.feeding ? `Flame: fed by the ${burner.source} tank, waiting for room` : 'Flame: out');
    }
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let amount = args.positionals.amount;
    let until = args.get('until');
    let slot = args.get('slot');
    let noWait = args.get('no-wait') === true;
    let all = amount === 'all';
    let count = all || amount === undefined ? undefined : parseCount(amount);
    if (!all && amount !== undefined && count === undefined) return command.fail(`${amount}: Not a count`);
    if (args.get('tank') && args.get('battery')) return command.fail('--tank and --battery cannot be used together');
    if (all && slot !== undefined) return command.fail('all and --slot cannot be used together');
    if (noWait && (all || until !== undefined || args.get('battery'))) return command.fail('--no-wait lights one item or one burn of a tank only');
    let turtle = requireTurtle('refuel');
    if (turtle === undefined) return;
    if (args.get('status')) return printStatus(turtle);
    let capacity = turtle.getEnergyCapacity();
    if (until !== undefined && until > capacity) return fail('refuel', `${until}: More than the capacity (${capacity})`);
    let target = until ?? capacity;
    let level = () => `energy is ${turtle.getEnergy()} / ${capacity}`;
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
        if (noWait && isBurning(turtle)) return fail('refuel', 'a flame burns already');
        let { burnt, notFuel } = burnTanks(turtle, count, target, noWait);
        if (burnt === 0 && turtle.getEnergy() < target) {
            return fail('refuel', notFuel === undefined ? 'the tanks are empty' : `${notFuel} is not a fuel`);
        }
        if (until !== undefined && turtle.getEnergy() < until) return short('fuel');
        return void console.log(`${noWait ? 'Lit' : 'Burnt'} ${burnt} mB; ${level()}`);
    }

    let selected = turtle.getSelectedSlot();
    try {
        if (!all && (until === undefined || count !== undefined || slot !== undefined)) {
            return fromSlot(turtle, slot ?? selected, count, target, capacity, noWait);
        }

        if (turtle.getEnergy() >= target) return void console.log(`Energy is ${turtle.getEnergy()} (${until === undefined ? 'full' : 'reached'})`);
        let items = 0;
        for (let s = 0; s < SLOTS && turtle.getEnergy() < target; s++) {
            if (turtle.getItemCount(s) === 0 || storedEnergy(turtle, s) !== undefined) continue;
            items += burnItems(turtle, s, undefined, target, false);
        }
        let charged = 0;
        for (let s = 0; s < SLOTS && turtle.getEnergy() < target; s++) {
            // A spare energy tool keeps its charge for when it is equipped.
            if (turtle.getItemCount(s) === 0 || turtle.isTool(s)) continue;
            charged += dischargeSlot(turtle, s, undefined, target);
        }
        let batteries = turtle.getEnergy() < target ? chargeFromBatteries(turtle, undefined, target, true) : 0;
        let tanks = turtle.getEnergy() < target ? burnTanks(turtle, undefined, target, false).burnt : 0;

        let parts: string[] = [];
        if (items > 0) parts.push(plural(items, 'item'));
        if (charged > 0) parts.push(`${charged} from energy items`);
        if (batteries > 0) parts.push(`${batteries} from the batteries`);
        if (tanks > 0) parts.push(`${tanks} mB from the tanks`);
        if (parts.length === 0) return fail('refuel', 'nothing to refuel from (no fuel, energy items, batteries or tanks)');
        if (until !== undefined && turtle.getEnergy() < until) return short('fuel');
        console.log(`Refuelled with ${list(parts)}; ${level()}`);
    } catch (e) {
        if (!(e instanceof Error) || turtleErrorCode(e) !== undefined) throw e;
        fail('refuel', e.message);
    } finally {
        turtle.select(selected);
    }
}

/**
 * `refuel [<count>]` / `--slot`: up to `count` (default one) fuel items, or the energy of an energy item (up to `count`,
 * default until `target`) from one slot.
 */
function fromSlot(turtle: TurtleModule, slot: number, count: number | undefined, target: number, capacity: number, noWait: boolean): void {
    let level = () => `energy is ${turtle.getEnergy()} / ${capacity}`;
    if (turtle.getItemCount(slot) === 0) return fail('refuel', `slot ${slot} is empty`);
    turtle.select(slot);
    let full = () => console.log(`Energy is ${turtle.getEnergy()} (${target >= capacity ? 'full' : 'reached'})`);
    let stored = storedEnergy(turtle, slot);
    if (stored === undefined && isFuel(turtle)) {
        if (turtle.getEnergy() >= target) return full();
        if (noWait && isBurning(turtle)) return fail('refuel', 'a flame burns already');
        // Named before it burns: a fast flame may be out before the burner is asked.
        let name = turtle.getItemDetail(slot)!.name;
        let items = burnItems(turtle, slot, noWait ? 1 : count ?? 1, target, noWait);
        if (noWait) return void console.log(`Lit ${name}; ${level()}`);
        return void console.log(`Refuelled with ${plural(items, 'item')}; ${level()}`);
    }
    if (stored === undefined) return fail('refuel', `slot ${slot} holds no fuel`);
    if (noWait) return fail('refuel', '--no-wait lights fuel only');
    if (turtle.getEnergy() >= target) return full();
    if (stored === 0) return fail('refuel', `slot ${slot}: ${turtle.getItemDetail(slot)!.name} is empty`);
    let charged = dischargeSlot(turtle, slot, count, target);
    console.log(`Charged ${charged} from slot ${slot}; ${level()}`);
}
