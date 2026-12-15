// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/equip.ts — what `equip` and `unequip` share: which device we are on.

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
