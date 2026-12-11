// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// exec — run a command as the command computer: `exec say hello`. Prints the command's messages on stdout and its
// error messages on stderr; the exit code is 1 when the command failed.

import { defineCommand } from 'util';
import { fail, requireCommands } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'exec',
    description: 'Run a Minecraft command as the command computer and print its output, error messages on stderr '
        + '(exit code 1 when it failed). Its words are passed on as they are.',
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
    try {
        let result = commands.exec(args.join(' ').replace(/^\//, ''));
        process.stdout.write(result.stdout);
        process.stderr.write(result.stderr);
    } catch (error: unknown) {
        let failure = error as CommandError;
        if (failure.code !== 'ERR_COMMAND_FAILED') return fail('exec', failure.message);
        // The command's own messages say why it failed.
        process.stdout.write(failure.stdout);
        process.stderr.write(failure.stderr);
        process.exitCode = failure.status;
    }
}
