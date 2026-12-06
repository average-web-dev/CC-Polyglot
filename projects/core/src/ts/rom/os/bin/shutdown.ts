// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// shutdown — turn the computer off.

import system from 'system';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'shutdown',
    description: 'Turn the computer off.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    console.log('Goodbye');
    system.shutdown();
}
