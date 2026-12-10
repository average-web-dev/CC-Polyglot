// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// turn — turn the turtle on the spot: `turn left`, `turn right 3`.

import { defineCommand } from 'util';
import { actionFailed, requireTurtle } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'turn',
    description: 'Turn the turtle on the spot.',
    positionals: [
        { name: 'direction', required: true, choices: ['left', 'right'] },
        { name: 'count', type: 'integer', min: 1, description: 'How often (default 1)' },
    ],
    examples: ['turn left', 'turn right 2'],
});

export function main(argv: string[]): void {
    let { direction, count = 1 } = command.parse(argv).positionals;
    let turtle = requireTurtle('turn');
    if (turtle === undefined) return;
    let turn = direction === 'left' ? turtle.turnLeft : turtle.turnRight;
    for (let done = 0; done < count; done++) {
        try {
            turn();
        } catch (e) {
            return actionFailed('turn', e, (message) => `${message} (${done} of ${count} done)`);
        }
    }
}
