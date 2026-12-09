// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// engine — the JavaScript engine this computer runs on, and the one it boots with next. GraalJS is the only one left
// (Rhino was removed in Phase 18.7); Phase 19 replaces the choice with the operating system's.
//
//   engine                     engine graaljs [-r]          engine default

import system from 'system';
import { defineCommand } from 'util';

/** The word that stands for the server's default engine. */
const DEFAULT_ENGINE = 'default';

export const command = defineCommand({
    name: 'engine',
    description: 'Show the JavaScript engine this computer runs on, or choose the one it boots with from its next '
        + 'boot on.',
    options: {
        reboot: { short: 'r', description: 'Reboot now to switch' },
    },
    positionals: [{
        name: 'engine',
        description: 'graaljs, or default for the server\'s default',
        choices: ['graaljs', DEFAULT_ENGINE],
    }],
    examples: ['engine', 'engine graaljs -r', 'engine default'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let engine = args.positionals.engine;
    if (engine === undefined) {
        let info = system.getEngine();
        console.log(`running: ${info.running}`);
        console.log(`next boot: ${info.selected ?? `${info.serverDefault} (the server's default)`}`);
        return;
    }
    system.setEngine(engine);
    let info = system.getEngine();
    let next = info.selected ?? info.serverDefault;
    if (next === info.running) {
        console.log(`This computer boots with ${next}.`);
    } else if (args.get('reboot')) {
        system.reboot();
    } else {
        console.log(`This computer boots with ${next} from its next boot on (reboot, or engine -r).`);
    }
}
