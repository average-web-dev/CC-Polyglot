// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/stripmine/miner.ts — what a stripmine turtle does: walk to a tunnel, dig it while looking at the
// blocks around it, follow ore veins, throw junk away, collect lava for fuel, seal fluids, walk home, unload. With items
// that hold items (shulker boxes, backpacks; internal/turtle_stash) what it mines goes into them, and it walks home to unload once they are full.
//
// Everything is driven by a state (JobState) saved after every move, so a job carries on where it stopped after the
// computer restarted (a server restart, the chunk unloaded):
// - A move is journaled: `pending` (direction and energy before it) is saved first, the new position after it. On
//   resume a pending move whose energy was spent has happened, otherwise it is done now; so the position is exact.
//   Without fuel use (turtlesNeedFuel off) GPS decides, if the job could locate itself at its start.
// - The heading (relative to the start) is kept in the state and every 90° turn is journaled the same way. A turn
//   costs nothing, so a restart in the middle of one leaves two headings possible: the turtle then turns once around,
//   detects the four blocks beside it and takes the heading that fits what it knows (where it came from is air, so
//   are the dug blocks of its tunnel; the chest is behind the start; the end of the tunnel is still rock).
// - Everything else is recomputed from the position and the phase (routes) or done again (looking around a block,
//   throwing junk away); vein following keeps its stack of frames in the state.

import { Stop, type Wait, clearBurner, dropAll, findItem, isBurning, move, placeFrom, refuelFor, restoreHand, turtleErrorCode } from '/rom/lib/internal/turtle_work';
import { Stash, type StashOptions, holdsItems } from '/rom/lib/internal/turtle_stash';
import {
    type Pattern, type Pos, START, bandBase, bandOf, entrance, route, routeLength,
} from '/rom/lib/internal/stripmine/plan';
import type { Store } from '/rom/lib/internal/stripmine/store';

/** Directions: the headings 0 ahead, 1 to the side the tunnels go to, 2 back, 3 the other side; then up and down. */
export const UP = 4;
export const DOWN = 5;
type Dir = number;

const DELTA: readonly (readonly [number, number, number])[] = [[0, 0, 1], [1, 0, 0], [0, 0, -1], [-1, 0, 0], [0, 1, 0], [0, -1, 0]];

function opposite(d: Dir): Dir {
    return d === UP ? DOWN : d === DOWN ? UP : (d + 2) % 4;
}

export const BUCKET = 'minecraft:bucket';
export const LAVA_BUCKET = 'minecraft:lava_bucket';
const LAVA = 'minecraft:lava';
/** Movements a lava bucket is worth (as in CC: 1000). */
const LAVA_MOVES = 1000;
/** How far the turtle follows a vein (blocks away from its tunnel). */
const MAX_VEIN = 24;
/** Free slots needed before digging on in a tunnel (a new kind of ore, and some slack). */
const MIN_FREE = 2;
/** Extra movements of fuel taken along for veins, on top of the way to a tunnel, through it and back. */
const VEIN_RESERVE = 64;

export const DEFAULT_ORES: readonly string[] = Object.freeze(['c:ores']);
export const DEFAULT_JUNK: readonly string[] = Object.freeze([
    'c:cobblestones', 'c:stones', 'c:gravels', 'c:netherracks', 'minecraft:dirt', 'minecraft:tuff',
    'minecraft:calcite', 'minecraft:dripstone_block', 'minecraft:flint',
]);
/** Junk that is kept (one stack) to seal fluids with: blocks that do not fall. */
const SEALING: readonly string[] = ['c:cobblestones', 'c:stones', 'c:netherracks', 'minecraft:dirt'];

export interface Options {
    length: number;
    /** How many tunnels; null: no end (until fuel, the chest or bedrock stop it). */
    tunnels: number | null;
    pattern: Pattern;
    /** Lay the tunnels out to the left. */
    left: boolean;
    /** Block ids or tags of what is mined beside the tunnels. */
    ores: string[];
    /** Item ids or tags of what is thrown away. */
    junk: string[];
    veins: boolean;
    /** Resume the job when the computer boots. */
    autostart: boolean;
}

export type Phase = 'toTunnel' | 'dig' | 'back' | 'tripBack' | 'home' | 'paused' | 'done';

/** A block whose neighbours are being looked at: the tunnel block (the first frame) or a block of a vein. */
interface Frame {
    dirs: Dir[];
    next: number;
    /** The way back to the block before (null for the tunnel block). */
    back: Dir | null;
    /** What is beside the block now, by direction, as far as it was looked at: true for a solid block. */
    known?: Record<number, boolean>;
}

type FrameChange = { kind: 'cell'; frame: Frame } | { kind: 'push'; frame: Frame } | { kind: 'pop' }
    // Out of a vein block to find the heading (kept in revisit), and back into it.
    | { kind: 'leave' } | { kind: 'revisit'; frame: Frame };

export interface JobState {
    version: 1;
    options: Options;
    /** Where the turtle faces (a heading, see Dir). */
    heading: number;
    /** The direction of the last move. */
    lastMove: Dir | null;
    /** After a restart in the middle of a turn: the headings it may have (found by look-around, see findHeading). */
    lost: number[] | null;
    /** Vein blocks left (upwards or downwards) to find the heading: walked into again once it is known. */
    revisit: Frame[];
    /** What was found beside the last tunnel block looked around (Frame.known), and where that block is. */
    beside: { at: Pos; known: Record<number, boolean> } | null;
    /** The world position at the start, if GPS knew it. */
    origin: { x: number; y: number; z: number } | null;
    pos: Pos;
    /** A move that was started (the direction, the energy before it, what it does to the frames), or a turn. */
    pending: { kind: 'move'; dir: Dir; energy: number; change: FrameChange | null }
        | { kind: 'turn'; from: number; to: number } | null;
    phase: Phase;
    /** The phase after 'home'. */
    after: Phase;
    /** While paused: the phase --resume continues with. */
    resumeAt: Phase;
    /** Why the job stopped early (going home, paused or done). */
    stop: string | null;
    tunnel: number;
    /** How far the current tunnel is dug. */
    reach: number;
    frames: Frame[];
    /** The junk kept to seal fluids. */
    sealItem: string | null;
    /** The most slots one tunnel has filled so far. */
    slotsPerTunnel: number;
    slotsAtStart: number;
    ores: number;
    oresAtStart: number;
}

export type Outcome = { kind: 'done' | 'paused' | 'stuck'; message: string };

/** How a Miner reports progress and waits for falling blocks (tests replace both). */
export interface MinerHooks {
    log?: (message: string) => void;
    wait?: Wait;
    /** The devices of the box modules (tests pass fakes). */
    device?: StashOptions['device'];
}

/**
 * Where GPS puts the turtle, or null. Always null for now: the miner runs synchronously, and since 18.7b GPS only has a
 * promise form (`gps/promises`). Without a fix an interrupted move is assumed not to have happened, as without a modem.
 */
function locateNow(): { x: number; y: number; z: number } | null {
    return null;
}

/** A fresh job's state. GPS is asked for the start position only when moves cost no fuel (see resolvePending). */
export function newJob(turtle: TurtleModule, options: Options): JobState {
    let origin: JobState['origin'] = null;
    if (!turtle.isEnergyNeeded()) {
        let point = locateNow();
        if (point !== null) origin = { x: Math.round(point.x), y: Math.round(point.y), z: Math.round(point.z) };
    }
    return {
        version: 1, options, heading: 0, lastMove: null, lost: null, revisit: [], beside: null, origin, pos: { ...START }, pending: null,
        phase: 'toTunnel', after: 'toTunnel', resumeAt: 'toTunnel', stop: null, tunnel: 0, reach: 0, frames: [], sealItem: null,
        slotsPerTunnel: 0, slotsAtStart: 0, ores: 0, oresAtStart: 0,
    };
}

function matches(filters: readonly string[], name: string, tags: ReadonlySet<string> | undefined): boolean {
    return filters.some((filter) => {
        let id = filter.startsWith('#') ? filter.slice(1) : filter;
        return id === name || tags?.has(id) === true;
    });
}

export class Miner {
    private heading: number;
    private readonly kinds = new Map<string, { junk: boolean; seal: boolean }>();
    private readonly pattern: Pattern;
    private readonly log: (message: string) => void;
    private readonly wait: Wait | undefined;
    private readonly device: StashOptions['device'];
    private stash: Stash | undefined;

    constructor(
        private readonly turtle: TurtleModule,
        readonly state: JobState,
        private readonly store: Store<JobState>,
        hooks: MinerHooks = {},
    ) {
        this.log = hooks.log ?? ((message) => console.log(message));
        this.wait = hooks.wait;
        this.device = hooks.device;
        this.pattern = state.options.pattern;
        this.heading = state.heading;
    }

    // ── Running the job ──────────────────────────────────────────────────────────────

    /** Work until the job is done, paused (fuel, a full chest) or stuck away from the start. */
    run(): Outcome {
        let state = this.state;
        // Fuel found is burnt for the way home and another tunnel; the rest goes into the boxes with the ores.
        this.stash = Stash.create(this.turtle, {
            keep: (name) => name === BUCKET || name === LAVA_BUCKET || name === state.sealItem,
            refuel: () => void refuelFor(this.turtle, routeLength(this.pattern, this.tunnelCell(), START)
                + state.frames.length + 2 * state.options.length + VEIN_RESERVE, this.wait),
            device: this.device,
            wait: this.wait,
        });
        restoreHand(this.turtle);
        if (state.phase === 'paused') {
            state.phase = state.resumeAt;
            state.stop = null;
            this.save();
        }
        for (;;) {
            try {
                this.resolvePending();
                if (state.lost !== null && !this.findHeading()) {
                    return {
                        kind: 'paused',
                        message: 'cannot tell which way the turtle faces after the restart: turn it to face along the '
                            + 'tunnels, then `stripmine --resume --facing-ahead`',
                    };
                }
                switch (state.phase) {
                    case 'toTunnel': this.toTunnel(); break;
                    case 'dig': this.digTunnel(); break;
                    case 'back': this.leaveTunnel(); break;
                    case 'tripBack': this.goTo(this.tunnelCell()); this.setPhase('dig'); break;
                    case 'home': this.comeHome(); break;
                    case 'paused': return { kind: 'paused', message: state.stop ?? 'paused' };
                    case 'done': return { kind: 'done', message: this.summary() };
                }
            } catch (error) {
                if (!(error instanceof Stop)) throw error;
                if (state.phase === 'home') {
                    if (this.atStart()) {
                        // Home, but the chest is full or missing: unload again when resumed.
                        state.stop = error.message;
                        state.resumeAt = 'home';
                        this.setPhase('paused');
                        continue;
                    }
                    let { x, y, z } = state.pos;
                    return { kind: 'stuck', message: `cannot get back to the start (${error.message}) at ${x}, ${y}, ${z}` };
                }
                state.stop = error.message;
                state.after = error.bedrock ? 'done' : state.phase === 'dig' ? 'tripBack' : state.phase;
                this.setPhase('home');
            }
        }
    }

    /** Whether a block (the chest) stands behind the turtle at the start. */
    hasChest(): boolean {
        this.face(2);
        let found = this.turtle.inspect() !== null;
        this.face(0);
        return found;
    }

    private summary(): string {
        let { tunnel, ores, stop } = this.state;
        let text = `${tunnel} tunnel${tunnel === 1 ? '' : 's'}, ${ores} ore block${ores === 1 ? '' : 's'}`;
        return stop === null ? `Done: ${text}` : `${stop[0].toUpperCase()}${stop.slice(1)} after ${text}`;
    }

    private setPhase(phase: Phase): void {
        this.state.phase = phase;
        this.save();
    }

    private save(): void {
        this.store.save(this.state);
    }

    private tunnelCell(): Pos {
        let { x, y } = entrance(this.pattern, this.state.tunnel);
        return { x, y, z: this.state.reach };
    }

    private atStart(): boolean {
        let { x, y, z } = this.state.pos;
        return x === 0 && y === 0 && z === 0 && this.state.frames.length <= 1;
    }

    private tunnelName(): string {
        let { tunnels } = this.state.options;
        return `Tunnel ${this.state.tunnel + 1}${tunnels === null ? '' : `/${tunnels}`}`;
    }

    private toTunnel(): void {
        let state = this.state;
        this.goTo(entrance(this.pattern, state.tunnel));
        state.reach = 0;
        state.frames = [];
        state.slotsAtStart = this.turtle.getInventorySize() - this.emptySlots();
        state.oresAtStart = state.ores;
        this.log(`${this.tunnelName()}…`);
        this.setPhase('dig');
    }

    /** Dig the tunnel ahead block by block, looking around every block. */
    private digTunnel(): void {
        let state = this.state;
        let { length } = state.options;
        for (;;) {
            if (state.frames.length > 0) this.explore();
            if (state.reach >= length) break;
            // Normally a no-op; after finding its heading the turtle may have moved down its shaft.
            this.goTo(this.tunnelCell());
            this.tidy();
            if (this.emptySlots() < MIN_FREE) {
                state.after = 'tripBack';
                this.setPhase('home');
                return;
            }
            let next = { ...this.tunnelCell(), z: state.reach + 1 };
            this.ensureFuel(1 + routeLength(this.pattern, next, START));
            try {
                this.step(0, { kind: 'cell', frame: { dirs: [UP, DOWN, 3, 1], next: 0, back: null } });
            } catch (error) {
                if (!(error instanceof Stop) || !error.bedrock) throw error;
                break; // Bedrock ahead: the tunnel ends here.
            }
            this.tidy();
        }
        this.setPhase('back');
    }

    /** Back at the entrance of the tunnel just dug: on to the next one, or home to unload or finish. */
    private leaveTunnel(): void {
        let state = this.state;
        this.goTo(entrance(this.pattern, state.tunnel));
        this.tidy();
        let used = this.turtle.getInventorySize() - this.emptySlots() - state.slotsAtStart;
        state.slotsPerTunnel = Math.max(state.slotsPerTunnel, used);
        this.stash?.stow();
        let found = state.ores - state.oresAtStart;
        this.log(`${this.tunnelName()} done: ${found} ore block${found === 1 ? '' : 's'}`);
        state.tunnel++;
        let { tunnels } = state.options;
        if (tunnels !== null && state.tunnel >= tunnels) {
            state.after = 'done';
            this.setPhase('home');
        } else if (this.emptySlots() <= Math.max(MIN_FREE, state.slotsPerTunnel)) {
            // Only nearly full: another tunnel might not fit.
            state.after = 'toTunnel';
            this.setPhase('home');
        } else {
            this.setPhase('toTunnel');
        }
    }

    /** Back to the start (out of a vein first), unload, and on with `after`. */
    private comeHome(): void {
        let state = this.state;
        while (state.frames.length > 1) this.popFrame();
        this.goTo(START);
        this.log('Unloading');
        this.unload();
        if (state.stop !== null && state.after !== 'done') {
            state.resumeAt = state.after;
            this.setPhase('paused');
        } else {
            this.setPhase(state.after);
        }
    }

    // ── Looking around a block, veins ─────────────────────────────────────────────────

    /** Look at the neighbours of the top frame's block, mining ores (and following them), until the tunnel block is done. */
    private explore(): void {
        let state = this.state;
        while (state.frames.length > 0) {
            let frame = state.frames[state.frames.length - 1];
            if (frame.next >= frame.dirs.length) {
                if (state.frames.length === 1) {
                    state.beside = { at: { ...state.pos }, known: frame.known ?? {} };
                    state.frames = [];
                    this.save();
                    return;
                }
                this.popFrame();
                continue;
            }
            let dir = frame.dirs[frame.next];
            let seen = this.inspect(dir);
            let known = frame.known ??= {};
            if (seen !== null && matches(state.options.ores, seen.name, seen.tags)) {
                frame.next++;
                state.ores++;
                this.mine(dir, known);
                continue;
            }
            if (seen === null) known[dir] = false;
            else if (seen.state.level === undefined) known[dir] = true;
            else if (state.frames.length === 1) known[dir] = this.handleFluid(dir, seen);
            frame.next++;
        }
    }

    /** Mine the ore in `dir`: walk in and look around it (a vein), or just dig it. Notes in `known` what is left. */
    private mine(dir: Dir, known: Record<number, boolean>): void {
        let state = this.state;
        this.tidy();
        known[dir] = true;
        if (this.emptySlots() === 0) return; // No room: leave it.
        let depth = state.frames.length; // The vein depth after walking in.
        let home = routeLength(this.pattern, this.tunnelCell(), START);
        if (state.options.veins && depth <= MAX_VEIN && refuelFor(this.turtle, 1 + depth + home, this.wait)) {
            let heading = dir < 4 ? dir : this.heading;
            let dirs = [UP, DOWN, heading, (heading + 1) % 4, (heading + 2) % 4, (heading + 3) % 4]
                .filter((d) => d !== opposite(dir));
            try {
                known[dir] = false;
                this.step(dir, { kind: 'push', frame: { dirs, next: 0, back: opposite(dir) } });
                this.tidy();
                return;
            } catch (error) {
                if (!(error instanceof Stop)) throw error;
                // Something in the way (a mob, an unbreakable block): dig it from here instead.
            }
        }
        known[dir] = !this.attempt(() => this.dig(dir));
        this.tidy();
    }

    private popFrame(): void {
        let frame = this.state.frames[this.state.frames.length - 1];
        this.ensureFuel(1);
        this.step(frame.back!, { kind: 'pop' });
    }

    /**
     * A fluid beside the tunnel: lava source → fuel (with an empty bucket), else seal it with junk. Returns whether a
     * solid block is there now.
     */
    private handleFluid(dir: Dir, block: BlockDetail): boolean {
        if (this.detect(dir)) return true; // A block with a level that is not a fluid (a composter …).
        if (block.name === LAVA && block.state.level === 0 && this.collectLava(dir)) return false;
        let slot = this.state.sealItem === null ? -1 : findItem(this.turtle, this.state.sealItem);
        if (slot === -1) return false;
        return this.attempt(() => this.place(slot, dir));
    }

    /**
     * Take a lava source into the burner and light it, while no flame burns: the lava bucket goes into the burner, which
     * keeps the empty bucket; that comes back into its slot.
     */
    private collectLava(dir: Dir): boolean {
        let turtle = this.turtle;
        if (!turtle.isEnergyNeeded() || isBurning(turtle)) return false;
        if (turtle.getEnergyCapacity() - turtle.getEnergy() < LAVA_MOVES * turtle.getEnergyPerMovement()) return false;
        // The burner must be empty for the lava bucket; a bucket left in it (a restart) comes out first.
        if (!clearBurner(turtle)) return false;
        let slot = findItem(turtle, BUCKET);
        if (slot === -1) return false;
        if (!this.attempt(() => this.place(slot, dir)) || turtle.getItemDetail(slot)?.name !== LAVA_BUCKET) return false;
        return this.withSlot(slot, () => {
            turtle.fillBurner(1);
            turtle.burn();
            turtle.emptyBurner();
            return true;
        });
    }

    // ── Inventory ────────────────────────────────────────────────────────────────

    private emptySlots(): number {
        let empty = 0;
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size; slot++) if (this.turtle.getItemCount(slot) === 0) empty++;
        return empty;
    }

    private withSlot<T>(slot: number, fn: () => T): T {
        let selected = this.turtle.getSelectedSlot();
        this.turtle.select(slot);
        try {
            return fn();
        } finally {
            this.turtle.select(selected);
        }
    }

    private kind(slot: number, name: string): { junk: boolean; seal: boolean } {
        let kind = this.kinds.get(name);
        if (kind === undefined) {
            let tags = this.turtle.getItemDetail(slot, true)?.tags;
            let junk = name !== BUCKET && name !== LAVA_BUCKET && matches(this.state.options.junk, name, tags);
            kind = { junk, seal: junk && matches(SEALING, name, tags) };
            this.kinds.set(name, kind);
        }
        return kind;
    }

    /** Throw junk away, keeping one stack of sealing material. */
    private tidy(): void {
        let turtle = this.turtle;
        let keep = -1;
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size; slot++) {
            if (turtle.getItemCount(slot) === 0) continue;
            let name = turtle.getItemDetail(slot)!.name;
            let kind = this.kind(slot, name);
            if (!kind.junk) continue;
            if (this.state.sealItem === null && kind.seal) this.state.sealItem = name;
            if (name === this.state.sealItem) {
                if (keep === -1) {
                    keep = slot;
                    continue;
                }
                this.withSlot(slot, () => {
                    try {
                        turtle.transferTo(keep);
                    } catch (e) {
                        // The kept stack is full: the rest is junk.
                        if (turtleErrorCode(e) !== 'ERR_TURTLE_NO_SPACE') throw e;
                    }
                });
                if (turtle.getItemCount(slot) === 0) continue;
            }
            // Not into the chest: at the start the turtle may face it.
            if (this.heading === 2 && this.atStart()) this.face(0);
            this.withSlot(slot, () => dropAll(turtle));
        }
        this.stash?.stow();
    }

    /**
     * At the start: empty the inventory into the chest behind (keeping buckets, the sealing stack and the items that
     * hold items), then those boxes.
     */
    private unload(): void {
        let turtle = this.turtle;
        let state = this.state;
        this.face(2);
        if (turtle.inspect() === null) throw new Stop('there is no chest behind the start');
        // Fuel for the next tunnel first, from what was found.
        let next = entrance(this.pattern, state.tunnel);
        let reserve = 2 * (routeLength(this.pattern, START, next) + state.options.length) + VEIN_RESERVE;
        refuelFor(turtle, reserve, this.wait);
        let sealSlot = state.sealItem === null ? -1 : findItem(turtle, state.sealItem);
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size; slot++) {
            if (turtle.getItemCount(slot) === 0 || slot === sealSlot) continue;
            let item = turtle.getItemDetail(slot)!;
            if (item.name === BUCKET || item.name === LAVA_BUCKET || holdsItems(item)) continue;
            this.withSlot(slot, () => dropAll(turtle));
            if (turtle.getItemCount(slot) > 0) throw new Stop('the chest behind the start is full');
        }
        if (this.stash !== undefined && !this.stash.emptyAll(() => void refuelFor(turtle, reserve, this.wait))) {
            throw new Stop('the chest behind the start is full');
        }
        this.face(0);
    }

    // ── Moving ──────────────────────────────────────────────────────────────────

    /** Turn without a journal (mirrored with --left: the tunnels' side is always "right"). */
    private rawTurn(right: boolean): void {
        if (right !== this.state.options.left) this.turtle.turnRight();
        else this.turtle.turnLeft();
    }

    /** One journaled 90° turn. */
    private turn(right: boolean): void {
        let state = this.state;
        let to = (this.heading + (right ? 1 : 3)) % 4;
        state.pending = { kind: 'turn', from: this.heading, to };
        this.save();
        this.rawTurn(right);
        this.heading = to;
        state.heading = to;
        state.pending = null;
        this.save();
    }

    private face(heading: number): void {
        let turns = (heading - this.heading + 4) % 4;
        if (turns === 3) this.turn(false);
        else for (let i = 0; i < turns; i++) this.turn(true);
    }

    /** The turtle faces ahead now (the user turned it): forget a lost heading. */
    facingAhead(): void {
        let state = this.state;
        if (state.pending?.kind === 'turn') state.pending = null;
        state.lost = null;
        state.heading = this.heading = 0;
        this.save();
    }

    /**
     * After a restart in the middle of a turn: find the heading by looking around (lookAround). Where the turtle knows
     * too little about the blocks beside it, it first moves up or down, which needs no heading: out of a vein block it
     * entered vertically, or down a shaft to its band's base row. False if it cannot tell.
     */
    private findHeading(): boolean {
        let state = this.state;
        let hint = state.lost!;
        for (;;) {
            if (this.lookAround(hint)) {
                // Back into the vein blocks it left, looking around them afresh.
                while (state.revisit.length > 0) {
                    let frame = state.revisit[state.revisit.length - 1];
                    this.ensureFuel(1);
                    this.step(opposite(frame.back!), { kind: 'revisit', frame: { ...frame, next: 0 } });
                }
                return true;
            }
            let top = state.frames[state.frames.length - 1];
            let { y, z } = state.pos;
            if (state.frames.length > 1 && (top.back === UP || top.back === DOWN)) {
                this.ensureFuel(1);
                this.step(top.back, { kind: 'leave' });
            } else if (state.frames.length <= 1 && z === 0 && y !== bandBase(this.pattern, bandOf(this.pattern, y))) {
                this.ensureFuel(1);
                this.step(DOWN, null);
            } else {
                return false;
            }
        }
    }

    /** Turn once around detecting the four sides, and take the heading that fits what the job knows about them. */
    private lookAround(hint: number[]): boolean {
        let state = this.state;
        // A restart while looking around leaves any heading possible.
        state.lost = [0, 1, 2, 3];
        this.save();
        // What is on each side, starting ahead: a solid block, a fluid (detect() calls it free) or air.
        let seen: ('solid' | 'fluid' | 'air')[] = [];
        for (let i = 0; i < 4; i++) {
            let block = this.turtle.inspect();
            seen.push(block === null ? 'air' : block.state.level === undefined ? 'solid' : 'fluid');
            this.rawTurn(true);
        }
        // For heading h, the block in direction d was seen at (d - h) mod 4.
        let at = (h: number, d: number) => seen[(d - h + 4) % 4];
        let { air, rock, hard } = this.knownAround();
        // Dug blocks are not solid (a fluid may have flowed in), recorded solid blocks are.
        let fits = [0, 1, 2, 3].filter((h) => [...air].every((d) => at(h, d) !== 'solid')
            && [...hard].every((d) => at(h, d) === 'solid'));
        // Prefer the heading under which dug blocks are plain air and likely rock is solid.
        let score = (h: number) => [...air].filter((d) => at(h, d) === 'air').length
            + [...rock].filter((d) => at(h, d) === 'solid').length;
        let best = Math.max(...fits.map(score));
        fits = fits.filter((h) => score(h) === best);
        if (fits.length > 1) fits = fits.filter((h) => hint.includes(h));
        if (fits.length !== 1) return false;
        state.heading = this.heading = fits[0];
        state.lost = null;
        this.save();
        return true;
    }

    /** The headings around the turtle whose block is surely air (dug by the job), surely solid, or most likely rock. */
    private knownAround(): { air: Set<number>; rock: Set<number>; hard: Set<number> } {
        let state = this.state;
        let air = new Set<number>();
        let rock = new Set<number>();
        let hard = new Set<number>();
        let { x, y, z } = state.pos;
        if (state.lastMove !== null && state.lastMove < 4) air.add(opposite(state.lastMove));
        let top = state.frames.length > 0 ? state.frames[state.frames.length - 1] : null;
        if (top !== null && top.back !== null && top.back < 4) air.add(top.back);
        let beside = top === null && state.beside !== null && state.beside.at.x === x && state.beside.at.y === y
            && state.beside.at.z === z ? state.beside.known : undefined;
        for (let [key, solid] of Object.entries(top?.known ?? beside ?? {})) {
            let dir = Number(key);
            if (dir < 4) (solid ? hard : air).add(dir);
        }
        // The base row of a band is dug from x = 0 to its farthest tunnel so far.
        let band = bandOf(this.pattern, y);
        if (z === 0 && y === bandBase(this.pattern, band)) {
            if (x > 0) air.add(3);
            else rock.add(3);
            if (x < this.galleryEnd(band)) air.add(1);
            else rock.add(1);
        }
        // Ahead of the gallery and the shafts is rock, except where a tunnel starts. Without these hints a restart in
        // the middle of a turn there can leave two headings that fit what the turtle knows.
        if (z === 0 && !this.tunnelStartsAt(x, y)) rock.add(0);
        let tunnel = entrance(this.pattern, state.tunnel);
        if (state.frames.length <= 1 && x === tunnel.x && y === tunnel.y) {
            // Until the turtle gets there, `reach` is still the previous tunnel's.
            let reach = this.reachedTunnel() ? state.reach : 0;
            if (z >= 1) air.add(2);
            if (z + 1 <= reach) air.add(0);
            else if (state.phase === 'dig' || state.phase === 'toTunnel') rock.add(0);
        }
        if (x === 0 && y === 0 && z === 0) hard.add(2); // the chest
        return { air, rock, hard };
    }

    /**
     * Whether the turtle got to the current tunnel: not on the way to it, nor once it is done (`tunnel` then counts the
     * next one, also on the way home and while paused before it).
     */
    private reachedTunnel(): boolean {
        let { phase, after, resumeAt } = this.state;
        let next = phase === 'paused' ? resumeAt : phase;
        if (next === 'home') next = after;
        return next === 'dig' || next === 'back' || next === 'tripBack';
    }

    /** Whether a tunnel dug so far, or the current one, starts at `x`, `y`. */
    private tunnelStartsAt(x: number, y: number): boolean {
        for (let index = 0; index <= this.state.tunnel; index++) {
            let start = entrance(this.pattern, index);
            if (start.x === x && start.y === y) return true;
        }
        return false;
    }

    /** How far the base row of `band` is surely dug (the x of its farthest tunnel reached so far). */
    private galleryEnd(band: number): number {
        let { width } = this.pattern;
        let first = band * width;
        let reached = this.reachedTunnel() ? this.state.tunnel : this.state.tunnel - 1;
        let last = Math.min(reached, first + width - 1);
        let end = 0;
        for (let index = first; index <= last; index++) end = Math.max(end, entrance(this.pattern, index).x);
        return end;
    }

    private inspect(dir: Dir): BlockDetail | null {
        if (dir === UP) return this.turtle.inspectUp();
        if (dir === DOWN) return this.turtle.inspectDown();
        this.face(dir);
        return this.turtle.inspect();
    }

    private detect(dir: Dir): boolean {
        if (dir === UP) return this.turtle.detectUp();
        if (dir === DOWN) return this.turtle.detectDown();
        this.face(dir);
        return this.turtle.detect();
    }

    private dig(dir: Dir): boolean {
        if (dir === UP) return this.turtle.digUp();
        if (dir === DOWN) return this.turtle.digDown();
        this.face(dir);
        return this.turtle.dig();
    }

    private place(slot: number, dir: Dir): boolean {
        if (dir === UP) return placeFrom(this.turtle, slot, 'up');
        if (dir === DOWN) return placeFrom(this.turtle, slot, 'down');
        this.face(dir);
        return placeFrom(this.turtle, slot, 'forward');
    }

    /**
     * Whether a dig or a place did something; an action the world refused (an unbreakable or protected block, a block
     * in the way) is `false` too, as the miner only works around it.
     */
    private attempt(action: () => boolean): boolean {
        try {
            return action();
        } catch (e) {
            if (turtleErrorCode(e) === undefined) throw e;
            return false;
        }
    }

    private ensureFuel(moves: number): void {
        if (!refuelFor(this.turtle, moves, this.wait) && !(this.stash?.fuelFor(moves) ?? false)) throw new Stop('low fuel');
    }

    /** Walk to `target` along the job's routes, digging what is in the way. */
    private goTo(target: Pos): void {
        for (let leg of route(this.pattern, this.state.pos, target)) {
            let dir: Dir = leg.axis === 'x' ? (leg.to > this.state.pos.x ? 1 : 3)
                : leg.axis === 'y' ? (leg.to > this.state.pos.y ? UP : DOWN)
                : (leg.to > this.state.pos.z ? 0 : 2);
            let [dx, dy, dz] = DELTA[dir];
            while (this.state.pos[leg.axis] !== leg.to) {
                let { x, y, z } = this.state.pos;
                this.ensureFuel(1 + routeLength(this.pattern, { x: x + dx, y: y + dy, z: z + dz }, START));
                this.step(dir, null);
            }
        }
    }

    /** One journaled move (after turning that way: turns have their own journal entries). */
    private step(dir: Dir, change: FrameChange | null): void {
        if (dir < 4) this.face(dir);
        this.state.pending = { kind: 'move', dir, energy: this.turtle.getEnergy(), change };
        this.save();
        try {
            this.perform(dir);
        } catch (error) {
            // Only a move that failed is forgotten. Anything else (the job ended: Ctrl+C, process.exit) may have
            // come after the move happened: resolvePending decides on the next run.
            if (error instanceof Stop) {
                this.state.pending = null;
                this.save();
            }
            throw error;
        }
        this.complete();
    }

    /** Move `dir`; the turtle already faces that way. */
    private perform(dir: Dir): void {
        move(this.turtle, dir === UP ? 'up' : dir === DOWN ? 'down' : 'forward', this.wait);
    }

    /** The pending move has happened: update the position and the frames. */
    private complete(): void {
        let state = this.state;
        let { dir, change } = state.pending as { dir: Dir; change: FrameChange | null };
        let [dx, dy, dz] = DELTA[dir];
        state.lastMove = dir;
        state.pos = { x: state.pos.x + dx, y: state.pos.y + dy, z: state.pos.z + dz };
        if (change?.kind === 'cell') {
            state.frames = [change.frame];
            state.reach = state.pos.z;
        } else if (change?.kind === 'push') {
            state.frames.push(change.frame);
        } else if (change?.kind === 'pop') {
            state.frames.pop();
        } else if (change?.kind === 'leave') {
            state.revisit.push(state.frames.pop()!);
        } else if (change?.kind === 'revisit') {
            state.revisit.pop();
            state.frames.push(change.frame);
        }
        state.pending = null;
        this.save();
    }

    /** After a restart: finish the move that was under way (it happened, or it is done now). */
    private resolvePending(): void {
        let pending = this.state.pending;
        if (pending === null) return;
        if (pending.kind === 'turn') {
            this.state.lost = [pending.from, pending.to];
            this.state.pending = null;
            this.save();
            return;
        }
        let moved = this.turtle.isEnergyNeeded() ? this.turtle.getEnergy() < pending.energy : this.locatedMoved();
        if (moved === undefined) {
            this.log('stripmine: cannot tell whether the last move happened (no fuel use, no GPS); assuming it did not');
        }
        if (moved) return this.complete();
        // Not moved: do it again (step() faces the way first, which needs the journal free).
        this.state.pending = null;
        this.save();
        this.step(pending.dir, pending.change);
    }

    /**
     * Whether the pending move happened, by GPS; undefined if GPS cannot tell. The world's axes are not known, but a
     * move changes the distance to the start (|x| + |z| across, y up) by one either way, whatever the heading.
     */
    private locatedMoved(): boolean | undefined {
        let { origin, pos, pending } = this.state;
        if (origin === null) return undefined;
        let point = locateNow();
        if (point === null) return undefined;
        let measure = (x: number, y: number, z: number) => `${Math.abs(x) + Math.abs(z)},${y}`;
        let here = measure(Math.round(point.x) - origin.x, Math.round(point.y) - origin.y, Math.round(point.z) - origin.z);
        let [dx, dy, dz] = DELTA[(pending as { dir: Dir }).dir];
        if (here === measure(pos.x + dx, pos.y + dy, pos.z + dz)) return true;
        if (here === measure(pos.x, pos.y, pos.z)) return false;
        return undefined;
    }
}

