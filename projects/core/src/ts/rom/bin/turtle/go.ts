// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// go — move the turtle: `go forward 3 up 2 left`. Every direction takes an optional count; `left` / `right` turn on
// the spot (use `turn` for the same), the rest moves.

import { defineCommand } from 'util';
import { actionFailed, parseCount, requireTurtle } from '/rom/lib/internal/program';

const DIRECTIONS = ['forward', 'back', 'up', 'down', 'left', 'right'] as const;

export const command = defineCommand({
    name: 'go',
    description: 'Move the turtle: directions forward (f), back (b), up (u), down (d), left (l), right (r), each with '
        + 'an optional count (default 1). left and right turn the turtle, the others move it.',
    positionals: [{ name: 'steps', required: true, variadic: true, placeholder: 'direction [count]' }],
    examples: ['go forward 3', 'go up 2 left f'],
});

type Step = { name: string; count: number };

const ALIASES: Record<string, string> = {
    forward: 'forward', f: 'forward', back: 'back', b: 'back', up: 'up', u: 'up', down: 'down', d: 'down',
    left: 'left', l: 'left', right: 'right', r: 'right',
};

export function main(argv: string[]): void {
    let args: string[] = command.parse(argv).positionals.steps;
    let steps: Step[] = [];
    for (let i = 0; i < args.length; i++) {
        let name = ALIASES[args[i]];
        if (name === undefined) return command.fail(`${args[i]}: Not a direction (${DIRECTIONS.join(', ')})`);
        let count = 1;
        if (i + 1 < args.length && /^\d+$/.test(args[i + 1])) {
            let parsed = parseCount(args[++i]);
            if (parsed === undefined) return command.fail(`${args[i]}: Not a positive count`);
            count = parsed;
        }
        steps.push({ name, count });
    }
    let turtle = requireTurtle('go');
    if (turtle === undefined) return;

    let actions: Record<string, () => boolean> = {
        forward: turtle.forward, back: turtle.back, up: turtle.up, down: turtle.down,
        left: turtle.turnLeft, right: turtle.turnRight,
    };
    for (let step of steps) {
        for (let done = 0; done < step.count; done++) {
            try {
                actions[step.name]();
            } catch (e) {
                return actionFailed('go', e, (message) => `${step.name}: ${message} (${done} of ${step.count} done)`);
            }
        }
    }
}
