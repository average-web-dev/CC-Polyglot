// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// time — the time of day in the world (12-hour clock) and the day.

import system from 'system';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'time',
    description: 'Print the time of day in the world and the day number.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    console.log(`The time is ${system.formatTime()} on Day ${system.day()}`);
}
