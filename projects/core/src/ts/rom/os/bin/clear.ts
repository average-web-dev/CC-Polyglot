// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// clear — clear the terminal and move the cursor to the top left.

import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'clear',
    description: 'Clear the terminal and move the cursor to the top left.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    process.stdout.cursorTo(0, 0);
    process.stdout.clearScreenDown();
}
