// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// auto-burn — the program of the service `auto-burn` (unit /rom/services/auto-burn.json): with the config key
// `turtle.autoBurn` on, it lights the next item in the turtle's burner whenever no flame burns and the turtle is below
// `turtle.autoBurnBelow` FE (by default its capacity). It only burns what is in the burner. The unit runs on
// turtles only.

import system from 'system';
import { defineCommand } from 'util';
import { autoBurn, cfg } from '/rom/lib/internal/auto_burn';

export const command = defineCommand({
    name: 'auto-burn',
    description: 'The program of the service auto-burn: light the next item in the turtle\'s burner while the turtle is '
        + 'below a level (config keys turtle.autoBurn, turtle.autoBurnBelow). Runs on turtles only.',
});

/** How often the energy is looked at besides the burner's events (moves spend it without an event). */
const CHECK_MS = 1000;

export function main(argv: string[]): void {
    command.parse(argv);
    let turtle: TurtleModule;
    try {
        turtle = require('turtle');
    } catch {
        return;
    }
    let check = () => void autoBurn(turtle);
    system.on('turtle_burner', check);
    system.on('turtle_burnt', check);
    cfg.on('change', check);
    setInterval(check, CHECK_MS);
    check();
}
