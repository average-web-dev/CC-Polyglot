// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// about — the version of CC: Polyglot and Minecraft, and where the project lives.

import system from 'system';
import util from 'util';

export const command = util.defineCommand({
    name: 'about',
    description: 'Print the version of CC: Polyglot and Minecraft, and where the project lives.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    console.log(util.styleText('yellow', system.getHost()));
    console.log('A JavaScript runtime for ComputerCraft, based on CC: Tweaked, running on GraalJS.');
    console.log('https://github.com/average-web-dev/CC-Polyglot');
}
