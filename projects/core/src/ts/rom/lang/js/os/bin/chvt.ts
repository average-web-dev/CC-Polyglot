// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// chvt <n> — show virtual console n (1 … the number of consoles), like Alt+n.

import screen from 'screen';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'chvt',
    description: 'Show virtual console n, like Alt+n (advanced computers have several).',
    positionals: [{ name: 'n', required: true, type: 'integer', description: 'The console, from 1' }],
    examples: ['chvt 2'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let n = args.positionals.n;
    let count = screen.getConsoleCount();
    if (count === 1) {
        fail('chvt', 'this computer has a single console');
        return;
    }
    if (n < 1 || n > count) command.fail(`console must be 1-${count}`);
    screen.show(n - 1);
}
