// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// grep — print the lines that match a pattern (a JavaScript regular expression), from files or stdin.
// Exit status: 0 a line matched, 1 none did, 2 an error.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lib/resolve';
import { lines, readStdin } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'grep',
    description: 'Print the lines of the files (or of stdin) that match a pattern, a JavaScript regular expression.',
    options: {
        'ignore-case': { short: 'i', description: 'Ignore upper / lower case' },
        'invert-match': { short: 'v', description: 'Print the lines that do not match' },
        'line-number': { short: 'n', description: 'Prefix each line with its number' },
        recursive: { short: 'r', description: 'Search the files of directories too' },
        count: { short: 'c', description: 'Print only the number of matching lines' },
        'files-with-matches': { short: 'l', description: 'Print only the names of files with a match' },
        'extended-regexp': { short: 'E', description: 'The pattern is a regular expression (always the case)' },
        'fixed-strings': { short: 'F', description: 'The pattern is plain text' },
    },
    positionals: [
        { name: 'pattern', required: true, description: 'What to look for' },
        { name: 'file', variadic: true, description: 'Files (default: stdin; `-`: stdin)', complete: 'file' },
    ],
    examples: ['grep -n main /rom/bin/bash.js', 'ls /rom/os/bin | grep -v s', 'grep -ri todo /home'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let pattern: string = args.positionals.pattern;
    if (args.get('fixed-strings')) pattern = pattern.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&');
    let re: RegExp;
    try {
        re = new RegExp(pattern, args.get('ignore-case') ? 'i' : '');
    } catch (error: unknown) {
        console.error(`grep: ${(error as Error).message}`);
        process.exitCode = 2;
        return;
    }
    let invert = args.get('invert-match');
    let files: string[] = args.positionals.file;
    let label = files.length > 1 || args.get('recursive');
    let matched = false;
    let failed = false;

    let search = (name: string, text: string) => {
        let count = 0;
        let out: string[] = [];
        lines(text).forEach((line, index) => {
            if (re.test(line) === invert) return;
            count++;
            if (args.get('count') || args.get('files-with-matches')) return;
            out.push((label ? `${name}:` : '') + (args.get('line-number') ? `${index + 1}:` : '') + line);
        });
        if (count > 0) matched = true;
        if (args.get('files-with-matches')) {
            if (count > 0) console.log(name);
        } else if (args.get('count')) {
            console.log((label ? `${name}:` : '') + count);
        } else if (out.length > 0) {
            process.stdout.write(out.join('\n') + '\n');
        }
    };

    let visit = (name: string, path: string) => {
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) {
            console.error(`grep: ${name}: No such file or directory`);
            failed = true;
        } else if (stat.isDirectory()) {
            if (!args.get('recursive')) {
                console.error(`grep: ${name}: Is a directory`);
                failed = true;
                return;
            }
            for (let entry of fs.readdirSync(path).sort()) {
                visit(name.replace(/\/$/, '') + '/' + entry, path.replace(/\/$/, '') + '/' + entry);
            }
        } else {
            search(name, fs.readFileSync(path, 'utf8') as string);
        }
    };

    if (files.length === 0) search('(standard input)', readStdin());
    for (let file of files) {
        if (file === '-') search('(standard input)', readStdin());
        else visit(file, resolve(cwd, file));
    }
    process.exitCode = failed ? 2 : matched ? 0 : 1;
}
