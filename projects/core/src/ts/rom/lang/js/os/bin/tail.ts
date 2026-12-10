// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tail — print the last lines (or bytes) of files or stdin; with -f, what is appended to the files afterwards.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail, fileError, numericArgs, readStdin } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'tail',
    description: 'Print the last 10 lines of each file (`-` or none: stdin).',
    options: {
        lines: { type: 'string', short: 'n', placeholder: '[+]n', description: 'The last n lines; +n: from line n on' },
        bytes: { type: 'string', short: 'c', placeholder: '[+]n', description: 'The last n bytes; +n: from byte n on' },
        follow: { short: 'f', description: 'Then print what is appended, until Ctrl+C' },
        retry: { short: 'F', description: 'As -f, and wait for files that do not exist yet' },
        'sleep-interval': { type: 'number', short: 's', default: 0.5, min: 0.05, placeholder: 'seconds', description: 'How often -f looks' },
        quiet: { short: 'q', description: 'No ==> name <== headers' },
        verbose: { short: 'v', description: 'Always print the headers' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['tail -n 20 /var/log/miner.log', 'tail -f /var/log/miner.log', 'ls | tail -3'],
});

/** A file being followed: how far it was read, and what was there, to notice a rewrite. */
interface Followed {
    name: string;
    path: string;
    offset: number;
    mtime: number;
    mark: Uint8Array;
    present: boolean;
    decoder: TextDecoder;
}

/** The last bytes before `offset`. */
function markOf(data: Uint8Array, offset: number): Uint8Array {
    return data.slice(Math.max(0, offset - 64), offset);
}

/** Whether `data` no longer holds what was read before: it was rewritten. */
function rewritten(file: Followed, data: Uint8Array): boolean {
    if (data.length < file.offset) return true;
    let mark = markOf(data, file.offset);
    return mark.some((byte, i) => byte !== file.mark[i]);
}

/** The part of `text` that tail prints: `spec` lines from the end, or from line `spec` on (`+n`). */
function lastLines(text: string, count: number, fromStart: boolean): string {
    if (!fromStart && count === 0) return '';
    let parts = text.split('\n');
    let ended = parts[parts.length - 1] === '';
    if (ended) parts.pop();
    let kept = fromStart ? parts.slice(Math.max(0, count - 1)) : parts.slice(-count);
    return kept.length === 0 ? '' : kept.join('\n') + (ended ? '\n' : '');
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(numericArgs(argv, ['-n', '--lines', '-c', '--bytes'], '-n'));
    let bytes = args.get('bytes');
    let spec = bytes ?? args.get('lines') ?? '10';
    if (!/^[-+]?\d+$/.test(spec)) command.fail(`invalid number of ${bytes === undefined ? 'lines' : 'bytes'}: '${spec}'`);
    let fromStart = spec.startsWith('+');
    let count = Math.abs(Number(spec));
    let files: string[] = args.positionals.file;
    if (files.length === 0) files = ['-'];
    let follow = args.get('follow') || args.get('retry');
    let headers = args.get('verbose') || files.length > 1 && !args.get('quiet');
    /** The file whose header was printed last. */
    let current: string | undefined;
    let header = (name: string) => {
        if (!headers || name === current) return;
        process.stdout.write(`${current !== undefined ? '\n' : ''}==> ${name === '-' ? 'standard input' : name} <==\n`);
        current = name;
    };
    let print = (data: Uint8Array) => {
        let decoder = new TextDecoder();
        if (bytes === undefined) {
            process.stdout.write(lastLines(decoder.decode(data), count, fromStart));
        } else {
            let start = fromStart ? Math.max(0, count - 1) : Math.max(0, data.length - count);
            process.stdout.write(decoder.decode(data.subarray(start)));
        }
    };

    let followed: Followed[] = [];
    for (let name of files) {
        if (name === '-') {
            let text = readStdin();
            header(name);
            if (bytes === undefined) process.stdout.write(lastLines(text, count, fromStart));
            else print(new TextEncoder().encode(text));
            continue;
        }
        let file: Followed = {
            name, path: resolve(cwd, name), offset: 0, mtime: 0, mark: new Uint8Array(0), present: false,
            decoder: new TextDecoder(),
        };
        try {
            file.mtime = fs.statSync(file.path).mtimeMs;
            let data = fs.readFileSync(file.path) as Uint8Array;
            header(name);
            print(data);
            file.offset = data.length;
            file.mark = markOf(data, data.length);
            file.present = true;
        } catch (error: unknown) {
            fileError('tail', name, error);
            if (!args.get('retry')) continue;
        }
        followed.push(file);
    }

    if (!follow || followed.length === 0) return;
    setInterval(() => {
        // Nobody reads the pipe any more (`tail -f log | head`): end now, not at the next write.
        let pipe = (process.stdout as { pipe?: { isEnded(): boolean } }).pipe;
        if (pipe !== undefined && pipe.isEnded()) process.kill(process.pid, 'SIGPIPE');
        for (let file of followed) {
            let stat = fs.statSync(file.path, { throwIfNoEntry: false });
            if (stat === undefined || stat.isDirectory()) {
                if (file.present) fail('tail', `${file.name}: file has become inaccessible`);
                file.present = false;
                file.offset = 0;
                continue;
            }
            let appeared = !file.present;
            if (appeared) {
                console.error(`tail: ${file.name}: has appeared; following new file`);
                file.present = true;
                file.decoder = new TextDecoder();
            } else if (stat.size === file.offset && stat.mtimeMs === file.mtime) {
                continue;
            }
            // TODO: there are no positional reads yet, so every change reads the whole file.
            let data: Uint8Array;
            try {
                data = fs.readFileSync(file.path) as Uint8Array;
            } catch (error: unknown) {
                fileError('tail', file.name, error);
                continue;
            }
            file.mtime = stat.mtimeMs;
            if (!appeared && rewritten(file, data)) {
                console.error(`tail: ${file.name}: file truncated`);
                file.offset = 0;
                file.decoder = new TextDecoder();
            }
            if (data.length === file.offset) continue;
            header(file.name);
            // Streaming: a character may be split between two writes of the file.
            process.stdout.write(file.decoder.decode(data.subarray(file.offset), { stream: true }));
            file.offset = data.length;
            file.mark = markOf(data, data.length);
        }
    }, args.get('sleep-interval') * 1000);
}
