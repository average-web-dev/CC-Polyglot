// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// which — what a command name runs: an alias of bash, a builtin or a program on PATH.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { programDirs } from '/rom/lang/js/lib/internal/path';
import { fail } from '/rom/lang/js/lib/internal/program';
import { builtins } from '/rom/lang/js/lib/internal/shell/builtins';
import { setting } from '/rom/lang/js/lib/internal/shell/settings';

export const command = defineCommand({
    name: 'which',
    description: 'Print what each name runs in bash: an alias, a builtin or the program on PATH.',
    options: { all: { short: 'a', description: 'Every match, not only the first' } },
    positionals: [{ name: 'name', required: true, variadic: true, complete: 'program' }],
    examples: ['which ls', 'which -a kill cd'],
});

function isProgram(path: string): boolean {
    let stat = fs.statSync(path, { throwIfNoEntry: false });
    return stat !== undefined && !stat.isDirectory();
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    for (let name of args.positionals.name as string[]) {
        let matches: string[] = [];
        if (name.includes('/')) {
            let path = resolve(cwd, name);
            if (isProgram(path) || isProgram(path + '.js')) matches.push(path);
        } else {
            let aliases = setting('aliases');
            if (Object.prototype.hasOwnProperty.call(aliases, name)) matches.push(`${name}: aliased to ${aliases[name]}`);
            if (Object.prototype.hasOwnProperty.call(builtins, name)) matches.push(`${name}: shell built-in command`);
            for (let dir of programDirs()) {
                let path = dir.replace(/\/+$/, '') + '/' + name;
                if (isProgram(path + '.js') || isProgram(path)) matches.push(path);
            }
        }
        if (matches.length === 0) fail('which', `no ${name} in (${programDirs().join(':')})`);
        else for (let match of args.get('all') ? matches : matches.slice(0, 1)) console.log(match);
    }
}
