// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// clear — clear the terminal and its scrollback, and move the cursor to the top left.

import { CSI } from '/rom/lang/js/lib/tty';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'clear',
    description: 'Clear the terminal and its scrollback, and move the cursor to the top left.',
    options: { 'keep-scrollback': { short: 'x', description: 'Keep the scrollback (Shift+PageUp still shows it)' } },
    examples: ['clear', 'clear -x'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    process.stdout.cursorTo(0, 0);
    process.stdout.clearScreenDown();
    if (!args.get('keep-scrollback')) process.stdout.write(CSI.clearScrollback);
}
