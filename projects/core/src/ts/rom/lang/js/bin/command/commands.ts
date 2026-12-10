// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// commands — list the commands this command computer may run: `commands [filter]` (a command name starts with the
// filter; `commands execute run` lists what follows `execute run`).

import { defineCommand } from 'util';
import { requireCommands } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'commands',
    description: 'List the commands this command computer may run: those starting with the filter, or with several '
        + 'words what may follow them (`commands execute run`).',
    positionals: [{ name: 'filter', variadic: true, placeholder: 'filter | path', complete: () => [] }],
    examples: ['commands', 'commands give', 'commands execute run'],
});

export function main(argv: string[]): void {
    let args: string[] = command.parse(argv).positionals.filter;
    let commands = requireCommands('commands');
    if (commands === undefined) return;
    // One word: a prefix of the top-level names; more: the sub-commands after that path.
    let names = args.length > 1 ? commands.list(...args) : commands.list();
    if (args.length === 1) names = names.filter((name) => name.startsWith(args[0]));
    for (let name of names) console.log(name);
}
