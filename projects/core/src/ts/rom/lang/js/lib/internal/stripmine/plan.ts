// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/stripmine/plan.ts — where stripmine's tunnels go and how the turtle walks between them. Pure
// geometry, no turtle.
//
// Coordinates are relative to the start: x to the side the tunnels are laid out to (right, or left with --left), y up,
// z ahead. The chest stands at (0, 0, -1). Every tunnel runs ahead from its entrance on the face z = 0 to z = length.
//
// The pattern: tunnel column c sits at x = c · spacing, y = (c · rise) mod height above its band's base. `width`
// columns make a band; the next band is `height` blocks above (or below, `down`) and is worked in the other direction,
// so the walk to the chest grows with the bands' height, not with the number of tunnels. As the pattern repeats every
// `height` rows, the bands join into one lattice.
//
// The turtle sees the cross around each tunnel block (the block itself, above, below, left and right). With the
// defaults (spacing 2, rise 2, height 4) the crosses do not overlap and every block it does not see has seen blocks on
// all four sides in the cross-section: 62.5 % of the rock is looked at, and every ore cluster of two or more blocks
// that is not a straight line along a tunnel is found. Spacing 1, rise 2, height 5 sees every block (100 %).

export interface Pattern {
    spacing: number;
    rise: number;
    height: number;
    /** Tunnels per band. */
    width: number;
    /** Stack the bands downwards. */
    down: boolean;
}

export interface Pos {
    x: number;
    y: number;
    z: number;
}

export const DEFAULT_PATTERN: Readonly<Pattern> = Object.freeze({ spacing: 2, rise: 2, height: 4, width: 8, down: false });

export const START: Readonly<Pos> = Object.freeze({ x: 0, y: 0, z: 0 });

function mod(a: number, n: number): number {
    return ((a % n) + n) % n;
}

/** The lowest row of band `band`. */
export function bandBase(pattern: Pattern, band: number): number {
    return (pattern.down ? -1 : 1) * band * pattern.height;
}

/** The band whose rows hold `y`. */
export function bandOf(pattern: Pattern, y: number): number {
    let band = pattern.down ? Math.ceil(-y / pattern.height) : Math.floor(y / pattern.height);
    return Math.max(0, band);
}

/** Where tunnel `index` (0, 1, …) starts: its entrance on the face z = 0. */
export function entrance(pattern: Pattern, index: number): Pos {
    let band = Math.floor(index / pattern.width);
    let step = index % pattern.width;
    let column = band % 2 === 0 ? step : pattern.width - 1 - step;
    return { x: column * pattern.spacing, y: bandBase(pattern, band) + mod(column * pattern.rise, pattern.height), z: 0 };
}

export type Axis = 'x' | 'y' | 'z';

/** One straight leg of a walk: along `axis` until the coordinate is `to`. */
export interface Leg {
    axis: Axis;
    to: number;
}

/**
 * The legs from `from` to `to`, through what the job has dug: out of a tunnel to the face, down (or up) its shaft to
 * the band's base row, along that row (to x = 0 and through the shaft there when the band changes), up the target's
 * shaft and into its tunnel.
 */
export function route(pattern: Pattern, from: Pos, to: Pos): Leg[] {
    let legs: Leg[] = [];
    let at = { ...from };
    let go = (axis: Axis, value: number) => {
        if (at[axis] === value) return;
        legs.push({ axis, to: value });
        at[axis] = value;
    };
    if (at.x !== to.x || at.y !== to.y) go('z', 0);
    if (at.x !== to.x) {
        let fromBand = bandOf(pattern, at.y);
        let toBand = bandOf(pattern, to.y);
        go('y', bandBase(pattern, fromBand));
        if (fromBand !== toBand) {
            go('x', 0);
            go('y', bandBase(pattern, toBand));
        }
        go('x', to.x);
    }
    go('y', to.y);
    go('z', to.z);
    return legs;
}

/** How many moves `route(pattern, from, to)` takes. */
export function routeLength(pattern: Pattern, from: Pos, to: Pos): number {
    let at = { ...from };
    let moves = 0;
    for (let leg of route(pattern, from, to)) {
        moves += Math.abs(leg.to - at[leg.axis]);
        at[leg.axis] = leg.to;
    }
    return moves;
}
