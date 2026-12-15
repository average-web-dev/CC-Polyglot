// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate — dig a square pit down to bedrock and come back:
//
//   excavate <diameter> [--depth <layers>]
//
// The pit is <diameter> × <diameter> blocks: the column the turtle stands on and the ones in front and to the right,
// starting at the layer below it. The turtle digs it layer by layer, empties its inventory into the chest behind the
// start when it is full (and again at the end), burns fuel items when it runs low, and walks home when it is done,
// at bedrock, when the fuel only just suffices for the way back, or when it cannot carry on. With items that hold items
// (shulker boxes, backpacks; one plugged in as a module or carried) what it digs goes into them, and it only walks
// home once they are full.

import { defineCommand } from 'util';
import { fail, requireTurtle } from '/rom/lib/internal/program';
import { Stash, holdsItems } from '/rom/lib/internal/turtle_stash';
import { Stop, canAfford, dropAll, emptySlot, move, refuelFor, requireMiningTool, stockBurner } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'excavate',
    description: 'Dig a square pit down to bedrock (or --depth layers) and bring everything back up; it goes home '
        + 'to refuel or unload when needed.',
    options: {
        depth: { type: 'integer', min: 1, placeholder: 'layers', description: 'Dig at most this many layers' },
    },
    positionals: [{ name: 'diameter', required: true, type: 'integer', min: 1, description: 'The side of the square' }],
    examples: ['excavate 5', 'excavate 3 --depth 10'],
});

/** The turtle's position (x to the right of the start, z ahead, depth below it) and heading (0 ahead, 1 right …). */
class Pit {
    x = 0;
    z = 0;
    depth = 0;
    heading = 0;
    stash: Stash | undefined;

    constructor(readonly turtle: TurtleModule) {}

    /** Movements needed to get from the current spot (or `x, z, depth`) back to the start. */
    homeCost(x = this.x, z = this.z, depth = this.depth): number {
        return Math.abs(x) + Math.abs(z) + depth;
    }

    /** Make sure `moves` more movements plus the way home are paid for, burning fuel items if needed. */
    ensureFuel(nextX: number, nextZ: number, nextDepth: number): void {
        let moves = 1 + this.homeCost(nextX, nextZ, nextDepth);
        if (!refuelFor(this.turtle, moves) && !(this.stash?.fuelFor(moves) ?? false)) throw new Stop('low fuel');
    }

    face(heading: number): void {
        let turns = (heading - this.heading + 4) % 4;
        if (turns === 3) this.turtle.turnLeft();
        else for (let i = 0; i < turns; i++) this.turtle.turnRight();
        this.heading = heading;
    }

    step(): void {
        let [dx, dz] = [[0, 1], [1, 0], [0, -1], [-1, 0]][this.heading];
        this.ensureFuel(this.x + dx, this.z + dz, this.depth);
        move(this.turtle, 'forward');
        this.x += dx;
        this.z += dz;
    }

    /**
     * Walk to `x, z` along x first ('xz') or z first ('zx'). In the first layer, which is dug row by row from the
     * start, only z-then-x leads home through dug cells and x-then-z leads back out to a spot already dug.
     */
    goTo(x: number, z: number, order: 'xz' | 'zx'): void {
        for (let axis of order) {
            if (axis === 'x' && x !== this.x) {
                this.face(x > this.x ? 1 : 3);
                while (this.x !== x) this.step();
            }
            if (axis === 'z' && z !== this.z) {
                this.face(z > this.z ? 0 : 2);
                while (this.z !== z) this.step();
            }
        }
    }

    down(): void {
        this.ensureFuel(this.x, this.z, this.depth + 1);
        move(this.turtle, 'down');
        this.depth++;
    }

    up(): void {
        // Going up is the way home: it is always paid for.
        if (!canAfford(this.turtle, 1)) refuelFor(this.turtle, 1);
        move(this.turtle, 'up');
        this.depth--;
    }

    /**
     * Back at the start, facing as at the beginning. Every layer above the current one is dug completely, so from the
     * second layer on the way leads through the one above (never through undug blocks of the current layer).
     */
    home(): void {
        if (this.depth >= 2) this.up();
        this.goTo(0, 0, 'zx');
        while (this.depth > 0) this.up();
        this.face(0);
    }

    /**
     * Empty the inventory and the boxes (internal/turtle_stash) into the chest behind the start (turtle at the start); the boxes stay.
     * Returns false if the chest is full.
     */
    unload(): boolean {
        let selected = this.turtle.getSelectedSlot();
        // Fuel found is kept in the burner rather than dropped into the chest.
        let burn = () => stockBurner(this.turtle);
        burn();
        this.face(2);
        let ok = true;
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size && ok; slot++) {
            if (this.turtle.getItemCount(slot) === 0 || holdsItems(this.turtle.getItemDetail(slot))) continue;
            this.turtle.select(slot);
            ok = dropAll(this.turtle);
        }
        if (ok && this.stash !== undefined) ok = this.stash.emptyAll(burn);
        this.turtle.select(selected);
        this.face(0);
        return ok;
    }
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let diameter = args.positionals.diameter;
    let maxDepth = args.get('depth') ?? Infinity;
    let turtle = requireTurtle('excavate');
    if (turtle === undefined || !requireMiningTool(turtle, 'excavate')) return;
    run(turtle, diameter, maxDepth);
}

function run(turtle: TurtleModule, diameter: number, maxDepth: number): void {
    let pit = new Pit(turtle);
    // Fuel found while digging is burnt for the way home and a layer; the rest goes into the boxes.
    pit.stash = Stash.create(turtle, { refuel: () => void refuelFor(turtle, pit.homeCost() + diameter * diameter) });
    let reason: string | undefined;
    let bedrock = false;
    let layers = 0;
    try {
        for (let layer = 1; layer <= maxDepth; layer++) {
            // Down one layer (at bedrock the dig below fails: that is the bottom).
            descend(pit);
            sweep(pit, diameter);
            layers = layer;
            console.log(`Layer ${layer} done`);
        }
    } catch (error) {
        if (!(error instanceof Stop)) throw error;
        if (error.bedrock) bedrock = true;
        else reason = error.message;
    }

    let homeError: string | undefined;
    try {
        pit.home();
        if (!pit.unload()) homeError = 'the chest behind the start is full';
    } catch (error) {
        if (!(error instanceof Stop)) throw error;
        homeError = `cannot get home (${error.message}) at ${pit.x}, ${pit.z}, depth ${pit.depth}`;
    }

    if (homeError !== undefined) return fail('excavate', homeError);
    if (reason !== undefined) return fail('excavate', `${reason} after ${layers} layer${layers === 1 ? '' : 's'}; back at the start`);
    let layerText = `${layers} layer${layers === 1 ? '' : 's'}`;
    console.log(bedrock ? `Reached bedrock after ${layerText}; back at the start` : `Done: ${layerText}`);
}

/** Dig and enter the layer below. */
function descend(pit: Pit): void {
    makeRoom(pit);
    pit.down();
}

/**
 * Dig every column of the current layer in rows. The turtle stands in one corner (the first layer: the start, the
 * next ones: where the layer above ended) and works towards the opposite one.
 */
function sweep(pit: Pit, diameter: number): void {
    let along = pit.x === 0 ? 1 : 3;
    let across = pit.z === 0 ? 0 : 2;
    for (let row = 0; row < diameter; row++) {
        for (let i = 1; i < diameter; i++) {
            makeRoom(pit);
            pit.face(along);
            pit.step();
        }
        if (row < diameter - 1) {
            makeRoom(pit);
            pit.face(across);
            pit.step();
            along = along === 1 ? 3 : 1;
        }
    }
}

/** Push what was dug into the boxes (internal/turtle_stash); once they (or the inventory, without boxes) are full, go unloading. */
function makeRoom(pit: Pit): void {
    pit.stash?.stow();
    if (emptySlot(pit.turtle) === -1) unloadTrip(pit);
}

/** Walk to the start, empty the inventory and come back to the same spot and heading. */
function unloadTrip(pit: Pit): void {
    let [x, z, depth, heading] = [pit.x, pit.z, pit.depth, pit.heading];
    pit.home();
    if (!pit.unload()) throw new Stop('the chest behind the start is full');
    // Back the same way: down the finished layers, across the one above the working layer, one down.
    let across = depth >= 2 ? depth - 1 : depth;
    while (pit.depth < across) pit.down();
    pit.goTo(x, z, 'xz');
    while (pit.depth < depth) pit.down();
    pit.face(heading);
}
