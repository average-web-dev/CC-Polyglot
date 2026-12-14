// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/equip.ts — what `equip` and `unequip` share: which device we are on, the sides and their upgrades.

import readline from 'readline';

export type Device = { kind: 'turtle'; turtle: TurtleModule } | { kind: 'pocket'; pocket: PocketModule };

/** The turtle or pocket module of this computer, or undefined. */
export function currentDevice(): Device | undefined {
    try {
        return { kind: 'turtle', turtle: require('turtle') };
    } catch {}
    try {
        return { kind: 'pocket', pocket: require('pocket') };
    } catch {}
    return undefined;
}

// TODO(#97): temporary second pocket slot: a pocket computer has a top and a bottom slot.
export type Side = 'left' | 'right' | 'top' | 'bottom';

export function isSide(text: string): text is Side {
    return text === 'left' || text === 'right' || text === 'top' || text === 'bottom';
}

/** Whether a side is a pocket computer's slot. */
export function isPocketSide(side: Side): side is 'top' | 'bottom' {
    return side === 'top' || side === 'bottom';
}

/** The sides of a turtle with (`used`) or without an upgrade (a plain loop: the calls block). */
export function sidesWhere(turtle: TurtleModule, used: boolean): ('left' | 'right')[] {
    let sides: ('left' | 'right')[] = [];
    for (let side of ['left', 'right'] as const) if ((equipped(turtle, side) !== null) === used) sides.push(side);
    return sides;
}

/** What a turtle carries on `side`. */
export function equipped(turtle: TurtleModule, side: 'left' | 'right'): ItemDetail | null {
    return side === 'left' ? turtle.getEquippedLeft() : turtle.getEquippedRight();
}

/** Ask which turtle side to use (stdin, a line). */
export function askSide(question: string): 'left' | 'right' | undefined {
    if (!process.stdin.isTTY) return undefined;
    let rl = readline.createInterface({ input: process.stdin, output: process.stdout });
    let answer: string;
    try {
        answer = rl.question(question + ' (left|right) ').trim().toLowerCase();
    } finally {
        rl.close();
    }
    return answer === 'left' || answer === 'right' ? answer : undefined;
}
