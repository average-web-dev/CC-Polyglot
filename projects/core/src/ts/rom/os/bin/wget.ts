// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// wget [-q] [-f] [-O file] <url> [file] — download a URL into a file; `wget run <url> [args…]` downloads a program and
// runs it. Without a file name, the last part of the URL's path is used (`index.html` for none; never outside the
// working directory). An existing file is not overwritten unless `-f` (force) or `-O` (an explicit name, as in Linux's
// wget) says so. Exit codes: 0 done, 1 failed, 2 wrong usage.

import fs from 'fs';
import os from 'os';
import path from 'path';
import { spawn } from '/rom/lib/child_process';
import { resolve } from '/rom/lib/resolve';
import { defineCommand } from 'util';
import { fail } from '/rom/lib/internal/program';
import { signalExitCode } from '/rom/lib/internal/constants';
import { Signal } from '/rom/lib/system';

export const command = defineCommand({
    name: 'wget',
    description: 'Download a URL into a file (default name: the last part of the URL\'s path, never outside the working '
        + 'directory); an existing file is kept unless -f or -O. `wget run <url> [args...]` downloads a program and runs it.',
    options: {
        quiet: { short: 'q', description: 'Print nothing but errors' },
        force: { short: 'f', description: 'Overwrite an existing file' },
        'output-document': { short: 'O', type: 'string', placeholder: 'file', complete: 'file', description: 'The file to write' },
    },
    positionals: [{ name: 'url', required: true, complete: () => ['run'] }, { name: 'file', complete: 'file' }],
    examples: ['wget https://example.com/prog.js', 'wget run https://example.com/hello.js a b'],
});

/** `wget run <url> [args...]`: the program's arguments are its own. */
const runCommand = defineCommand({
    name: 'wget run',
    positionals: [{ name: 'url', required: true }, { name: 'args', variadic: true, passthrough: true }],
});

/** Download `url`; returns its bytes, or undefined (reported). */
function download(url: string): Promise<Uint8Array | undefined> {
    // Promise callbacks, not try / catch around awaits: Rhino loses the catch binding in the generator Babel makes of
    // `async` code.
    return fetch(url).then((response) => {
        if (response.ok) return response.bytes();
        fail('wget', `${url}: ${response.status} ${response.statusText}`.replace(/\s+$/, ''));
        return undefined;
    }).catch((error: any) => {
        fail('wget', `${url}: ${error?.cause?.message ?? error?.message ?? error}`);
        return undefined;
    });
}

/** The file name for a URL: the last part of its path, decoded, without any directory part. */
function nameFrom(url: string): string {
    let last = new URL(url).pathname.split('/').filter((part) => part !== '').pop();
    if (last === undefined) return 'index.html';
    let name = path.basename(decodeURIComponent(last));
    return name === '' || name === '.' || name === '..' ? 'index.html' : name;
}

export async function main(argv: string[], cwd: string): Promise<void> {
    if (argv[0] === 'run') {
        let parsed = runCommand.parse(argv.slice(1));
        let url: string = parsed.positionals.url;
        let rest: string[] = parsed.positionals.args;
        let bytes = await download(url);
        if (bytes === undefined) return;
        let file = path.join(os.tmpdir(), `wget-${Date.now()}.js`);
        try {
            fs.mkdirSync(os.tmpdir(), { recursive: true });
            fs.writeFileSync(file, bytes);
            // Not spawnSync: this code runs after an await, so it waits without blocking the process.
            let child = spawn(file, rest, { cwd, stdio: 'inherit' });
            process.exitCode = await new Promise<number>((done) => {
                child.on('exit', (code: number | null, signal: string | null) => {
                    done(code ?? signalExitCode(Signal[signal as SignalName] ?? 0));
                });
            });
        } catch (error: any) {
            fail('wget', error?.message ?? String(error));
        } finally {
            try {
                fs.rmSync(file, { force: true });
            } catch {
                // The temporary file stays; /tmp is not kept.
            }
        }
        return;
    }

    let args = command.parse(argv);
    let quiet = args.get('quiet') as boolean;
    let force = args.get('force') as boolean;
    let output = args.get('output-document') as string | undefined;
    let url: string = args.positionals.url;
    let name: string | undefined = args.positionals.file;
    try {
        new URL(url);
    } catch {
        return command.fail(`${url}: not a valid url`);
    }
    let file: string;
    try {
        file = output ?? name ?? nameFrom(url);
    } catch {
        return fail('wget', `${url}: cannot make a file name from the url`);
    }
    if (output === undefined && !force && fs.existsSync(resolve(cwd, file))) {
        return fail('wget', `${file}: File exists (-f overwrites it)`);
    }
    if (!quiet) console.log(`Downloading ${url}`);
    let bytes = await download(url);
    if (bytes === undefined) return;
    try {
        fs.writeFileSync(resolve(cwd, file), bytes);
    } catch (error: any) {
        return fail('wget', `${file}: ${error?.message ?? error}`);
    }
    if (!quiet) console.log(`Saved ${bytes.length} bytes to ${file}`);
}
