// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// exec — run a command as the command computer: `exec say hello`. Prints the command's output; the exit code is 1
// when the command failed.

import { defineCommand } from 'util';
import { fail, requireCommands } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'exec',
    description: 'Run a Minecraft command as the command computer and print its output (exit code 1 when it failed). '
        + 'Its words are passed on as they are.',
    positionals: [{ name: 'command', required: true, variadic: true, complete: () => [] }],
    examples: ['exec say hello', 'exec time set day'],
});

export function main(argv: string[]): void {
    // The words are the Minecraft command's, options included (`exec say -h`): only a lone --help / -h, or nothing, is
    // parsed.
    if (argv.length === 0 || (argv.length === 1 && /^(-h|--help)$/.test(argv[0]!))) command.parse(argv);
    let args = argv[0] === '--' ? argv.slice(1) : argv;
    let commands = requireCommands('exec');
    if (commands === undefined) return;
    let result = commands.exec(args.join(' ').replace(/^\//, ''));
    for (let line of result.output) console.log(line);
    if (!result.success) fail('exec', 'the command failed');
}
