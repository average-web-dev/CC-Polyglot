// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// sleep — wait for a number of seconds (fractions too; added up when several are given).

import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'sleep',
    description: 'Wait for the given number of seconds (fractions allowed; several are added up).',
    positionals: [{
        name: 'seconds', required: true, variadic: true, type: 'number',
        validate: (n: number) => n >= 0 || 'must not be negative',
    }],
    examples: ['sleep 0.5', 'sleep 10 &'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let total = (args.positionals.seconds as number[]).reduce((sum, n) => sum + n, 0);
    setTimeout(() => { /* done */ }, total * 1000);
}
