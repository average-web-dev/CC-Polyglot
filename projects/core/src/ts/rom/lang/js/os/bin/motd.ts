// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/os/bin/motd.ts — print the message of the day (the shell shows it when a console starts, see motd.enabled).

import { defineCommand, styleText } from 'util';
import { motdText, MOTD_FILE } from '/rom/lang/js/lib/internal/shell/motd';

export const command = defineCommand({
    name: 'motd',
    description: `Print the message of the day: ${MOTD_FILE} if it exists, else a random tip. A console's shell shows it `
        + 'when it starts, unless motd.enabled is false (`config set motd.enabled false`).',
});

export function main(argv: string[]): void {
    command.parse(argv);
    let text = motdText();
    if (text !== undefined) console.log(process.stdout.isTTY ? styleText('yellow', text) : text);
}
