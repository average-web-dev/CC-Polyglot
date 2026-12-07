// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// sleep — wait for a while (fractions and the units s, m, h, d; several arguments are added up).

import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'sleep',
    description: 'Wait for the given time: seconds (fractions allowed), or with a unit s, m, h or d. Several are added up.',
    positionals: [{ name: 'time', required: true, variadic: true }],
    examples: ['sleep 0.5', 'sleep 1m 30s', 'sleep 10 &'],
});

const UNITS: Record<string, number> = { '': 1, s: 1, m: 60, h: 3600, d: 86400 };

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let total = 0;
    for (let time of args.positionals.time as string[]) {
        let match = /^(\d+(?:\.\d*)?|\.\d+)([smhd]?)$/.exec(time);
        if (match === null) command.fail(`invalid time interval '${time}'`);
        total += Number(match![1]) * UNITS[match![2]!]!;
    }
    setTimeout(() => { /* done */ }, total * 1000);
}
