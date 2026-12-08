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
    // The game clock is the UTC time of system.gameDate() (day 1 = 1970-01-01).
    let date = system.gameDate();
    let hours = date.getUTCHours();
    let minutes = String(date.getUTCMinutes()).padStart(2, '0');
    let clock = `${hours % 12 === 0 ? 12 : hours % 12}:${minutes} ${hours < 12 ? 'AM' : 'PM'}`;
    console.log(`The time is ${clock} on Day ${Math.floor(date.getTime() / 86400000) + 1}`);
}
