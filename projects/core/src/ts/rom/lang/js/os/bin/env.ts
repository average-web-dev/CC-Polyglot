// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// env — print the environment, or run a program with more variables.

import { spawnSync } from 'child_process';
import system from 'system';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';
import { ExitCode, signalExitCode } from '/rom/lang/js/lib/internal/constants';

export const command = defineCommand({
    name: 'env',
    description: 'Without a program: print the environment variables. With one: run it with the NAME=value assignments before it.',
    positionals: [{ name: 'words', placeholder: 'name=value… program args', variadic: true, passthrough: true, complete: 'program' }],
    examples: ['env', 'env GREETING=hi js', 'env | grep PATH'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let words: string[] = args.positionals.words.slice();
    let assignments: Record<string, string> = {};
    while (words.length > 0) {
        let match = /^([^=\/]+)=([\s\S]*)$/.exec(words[0]!);
        if (match === null) break;
        assignments[match[1]!] = match[2]!;
        words.shift();
    }
    let program = words.shift();
    if (program === undefined) {
        let all: Record<string, string | undefined> = { ...process.env, ...assignments };
        for (let name of Object.keys(all).sort()) console.log(`${name}=${all[name]}`);
        return;
    }
    let result = spawnSync(program, words, { env: assignments });
    if (result.error !== undefined) {
        fail('env', `'${program}': No such file or directory`);
        process.exitCode = ExitCode.NOT_FOUND;
        return;
    }
    process.exitCode = result.status ?? signalExitCode(system.Signal[result.signal as SignalName] ?? 0);
}
