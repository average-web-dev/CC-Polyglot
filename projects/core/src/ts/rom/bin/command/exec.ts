// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// exec — run a command as the command computer: `exec say hello`. Prints the command's output; the exit code is 1
// when the command failed.

import { fail, usageError, requireCommands, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: exec <command…>';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    if (args.length === 0) return usageError(USAGE);
    let commands = requireCommands('exec');
    if (commands === undefined) return;
    let result = commands.exec(args.join(' ').replace(/^\//, ''));
    for (let line of result.output) console.log(line);
    if (!result.success) fail('exec', 'the command failed');
}
