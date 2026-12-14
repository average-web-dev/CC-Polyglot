// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/auto_burn.ts — the turtle's automatic burner (#118): the config keys `turtle.autoBurn` /
// `turtle.autoBurnBelow` and the check the service `auto-burn` runs. Nothing burns by itself: only with autoBurn on,
// and only what is already in the burner (a player or a script put it there).

import config from 'config';

export const cfg = config.define('turtle', {
    autoBurn: {
        type: 'boolean', default: false,
        description: 'Light the next item in the turtle\'s burner while no flame burns and the energy is below '
            + 'autoBurnBelow (service auto-burn).',
    },
    autoBurnBelow: {
        type: 'any', default: null,
        validate: (value) => value === null || (Number.isInteger(value) && (value as number) >= 0)
            ? undefined : 'an energy level in FE (a whole number, at least 0), or null',
        description: 'The energy level, in FE, below which autoBurn lights the next item (null, the default: the '
            + 'turtle\'s capacity, so whenever it is not full).',
    },
});

/**
 * Light the next item in the burner if autoBurn is on, no flame burns, the turtle is below the threshold and the
 * burner holds fuel. Returns whether it lit one.
 */
export function autoBurn(turtle: TurtleModule): boolean {
    if (!cfg.get('autoBurn')) return false;
    let burner = turtle.getBurner();
    if (burner.burning || burner.feeding || burner.item === null || burner.item.energy !== undefined) return false;
    let below = (cfg.get('autoBurnBelow') as number | null) ?? turtle.getEnergyCapacity();
    if (turtle.getEnergy() >= below) return false;
    try {
        turtle.burn();
        return true;
    } catch (e) {
        let code = (e as { code?: unknown } | null)?.code;
        // No fuel (an empty bucket), or someone else lit it just now.
        if (code === 'ERR_TURTLE_NOT_FUEL' || code === 'ERR_TURTLE_BUSY') return false;
        throw e;
    }
}
