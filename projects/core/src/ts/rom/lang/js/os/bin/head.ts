// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// head — print the first lines (or bytes) of files or stdin.

import { defineCommand } from 'util';
import { eachLine, numericArgs, readBytes, readChunk, readStdin, readText } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'head',
    description: 'Print the first 10 lines of each file (`-` or none: stdin).',
    options: {
        lines: { type: 'string', short: 'n', placeholder: '[-]n', description: 'The first n lines; -n: all but the last n' },
        bytes: { type: 'string', short: 'c', placeholder: '[-]n', description: 'The first n bytes; -n: all but the last n' },
        quiet: { short: 'q', description: 'No ==> name <== headers' },
        verbose: { short: 'v', description: 'Always print the headers' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['head -n 3 /rom/motd.txt', 'ls | head -2'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(numericArgs(argv, ['-n', '--lines', '-c', '--bytes'], '-n'));
    let bytes = args.get('bytes');
    let spec = bytes ?? args.get('lines') ?? '10';
    if (!/^[-+]?\d+$/.test(spec)) command.fail(`invalid number of ${bytes === undefined ? 'lines' : 'bytes'}: '${spec}'`);
    let allBut = spec.startsWith('-');
    let count = Math.abs(Number(spec));
    let files: string[] = args.positionals.file;
    if (files.length === 0) files = ['-'];
    let headers = args.get('verbose') || files.length > 1 && !args.get('quiet');
    let printed = 0;
    let header = (file: string) => {
        if (headers) process.stdout.write(`${printed > 0 ? '\n' : ''}==> ${file === '-' ? 'standard input' : file} <==\n`);
        printed++;
    };

    /** The first `count` bytes of stdin, as they arrive: the writer may never end. */
    let firstBytes = () => {
        let left = count;
        let encoder = new TextEncoder();
        while (left > 0) {
            let chunk = readChunk();
            if (chunk === undefined) return;
            let data = encoder.encode(chunk);
            process.stdout.write(data.length <= left ? chunk : new TextDecoder().decode(data.subarray(0, left)));
            left -= data.length;
        }
    };

    for (let file of files) {
        if (bytes !== undefined) {
            if (file === '-' && !allBut) {
                header(file);
                firstBytes();
                continue;
            }
            let data = file === '-' ? new TextEncoder().encode(readStdin()) : readBytes('head', file, cwd);
            if (data === undefined) continue;
            header(file);
            let end = allBut ? Math.max(0, data.length - count) : Math.min(count, data.length);
            process.stdout.write(new TextDecoder().decode(data.subarray(0, end)));
            continue;
        }
        let started = false;
        let seen = 0;
        let held: string[] = [];
        let write = (line: string) => {
            if (!started) { header(file); started = true; }
            process.stdout.write(line);
        };
        // Nothing is wanted: do not wait for input, but still report a file that cannot be read.
        let ok = count === 0 && !allBut ? file === '-' || readText('head', file, cwd) !== undefined : eachLine('head', file, cwd, (line, newline) => {
            let whole = newline ? line + '\n' : line;
            if (!allBut) {
                write(whole);
                return ++seen < count;
            }
            held.push(whole);
            if (held.length > count) write(held.shift()!);
            return true;
        });
        if (ok && !started) header(file);
    }
}
