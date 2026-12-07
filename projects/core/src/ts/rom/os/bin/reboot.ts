// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// reboot — restart the computer.

import system from 'system';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'reboot',
    description: 'Restart the computer.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    console.log('Goodbye');
    system.reboot();
}
