// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// go — move the turtle: `go forward 3 up 2 left`. Every direction takes an optional count; `left` / `right` turn on
// the spot (use `turn` for the same), the rest moves.

import { fail, parseCount, requireTurtle, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = [
    'Usage: go <direction> [count] [<direction> [count]] …',
    '  directions: forward (f), back (b), up (u), down (d), left (l), right (r)',
    '  left and right turn the turtle; the others move it; count defaults to 1',
].join('\n');

type Step = { name: string; count: number };

const ALIASES: Record<string, string> = {
    forward: 'forward', f: 'forward', back: 'back', b: 'back', up: 'up', u: 'up', down: 'down', d: 'down',
    left: 'left', l: 'left', right: 'right', r: 'right',
};

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let steps: Step[] = [];
    for (let i = 0; i < args.length; i++) {
        let name = ALIASES[args[i]];
        if (name === undefined) return usageError(USAGE, `${args[i]}: Not a direction`, 'go');
        let count = 1;
        if (i + 1 < args.length && /^\d+$/.test(args[i + 1])) {
            let parsed = parseCount(args[++i]);
            if (parsed === undefined) return usageError(USAGE, `${args[i]}: Not a positive count`, 'go');
            count = parsed;
        }
        steps.push({ name, count });
    }
    if (steps.length === 0) return usageError(USAGE);
    let turtle = requireTurtle('go');
    if (turtle === undefined) return;

    let actions: Record<string, () => Result> = {
        forward: turtle.forward, back: turtle.back, up: turtle.up, down: turtle.down,
        left: turtle.turnLeft, right: turtle.turnRight,
    };
    for (let step of steps) {
        for (let done = 0; done < step.count; done++) {
            let result = actions[step.name]();
            if (!result.success) {
                return fail('go', `${step.name}: ${result.reason} (${done} of ${step.count} done)`);
            }
        }
    }
}
