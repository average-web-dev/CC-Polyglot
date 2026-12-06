// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// commands — list the commands this command computer may run: `commands [filter]` (a command name starts with the
// filter; `commands execute run` lists what follows `execute run`).

import { requireCommands, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: commands [filter | path…]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let commands = requireCommands('commands');
    if (commands === undefined) return;
    // One word: a prefix of the top-level names; more: the sub-commands after that path.
    let names = args.length > 1 ? commands.list(...args) : commands.list();
    if (args.length === 1) names = names.filter((name) => name.startsWith(args[0]));
    for (let name of names) console.log(name);
}
