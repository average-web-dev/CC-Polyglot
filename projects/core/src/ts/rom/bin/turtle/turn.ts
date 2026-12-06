// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// turn — turn the turtle on the spot: `turn left`, `turn right 3`.

import { fail, parseCount, requireTurtle, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: turn <left|right> [count]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let [direction, countText, ...extra] = args;
    if ((direction !== 'left' && direction !== 'right') || extra.length > 0) return usageError(USAGE);
    let count = countText === undefined ? 1 : parseCount(countText);
    if (count === undefined) return usageError(USAGE, `${countText}: Not a positive count`, 'turn');
    let turtle = requireTurtle('turn');
    if (turtle === undefined) return;
    let turn = direction === 'left' ? turtle.turnLeft : turtle.turnRight;
    for (let done = 0; done < count; done++) {
        let result = turn();
        if (!result.success) return fail('turn', `${result.reason} (${done} of ${count} done)`);
    }
}
