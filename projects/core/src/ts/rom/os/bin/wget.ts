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
import { unwrap } from 'async';
import { run } from '/rom/lib/child_process';
import { resolve } from '/rom/lib/resolve';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = `Usage: wget [-q] [-f] [-O file] <url> [file]
       wget run <url> [args...]`;

/** Download `url`; returns its bytes, or undefined (reported). */
function download(url: string): Uint8Array | undefined {
    try {
        let response = unwrap(fetch(url)) as Response;
        if (!response.ok) {
            fail('wget', `${url}: ${response.status} ${response.statusText}`.replace(/\s+$/, ''));
            return undefined;
        }
        return unwrap(response.bytes()) as Uint8Array;
    } catch (error: any) {
        fail('wget', `${url}: ${error?.cause?.message ?? error?.message ?? error}`);
        return undefined;
    }
}

/** The file name for a URL: the last part of its path, decoded, without any directory part. */
function nameFrom(url: string): string {
    let last = new URL(url).pathname.split('/').filter((part) => part !== '').pop();
    if (last === undefined) return 'index.html';
    let name = path.basename(decodeURIComponent(last));
    return name === '' || name === '.' || name === '..' ? 'index.html' : name;
}

export function main(args: string[], cwd: string): void {
    if (wantsHelp(args, USAGE)) return;
    if (args[0] === 'run') {
        let [, url, ...rest] = args;
        if (url === undefined) return usageError(USAGE, 'no url given', 'wget');
        let bytes = download(url);
        if (bytes === undefined) return;
        let file = path.join(os.tmpdir(), `wget-${Date.now()}.js`);
        try {
            fs.mkdirSync(os.tmpdir(), { recursive: true });
            fs.writeFileSync(file, bytes);
            process.exitCode = run(file, rest, { cwd });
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

    let quiet = false;
    let force = false;
    let output: string | undefined;
    let positional: string[] = [];
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        if (arg === '-q') quiet = true;
        else if (arg === '-f') force = true;
        else if (arg === '-O') {
            output = args[++i];
            if (output === undefined) return usageError(USAGE, '-O needs a file name', 'wget');
        } else if (arg.startsWith('-') && arg.length > 1) return usageError(USAGE, `unknown option ${arg}`, 'wget');
        else positional.push(arg);
    }
    if (positional.length < 1 || positional.length > 2) return usageError(USAGE);
    let [url, name] = positional;
    try {
        new URL(url);
    } catch {
        return usageError(USAGE, `${url}: not a valid url`, 'wget');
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
    let bytes = download(url);
    if (bytes === undefined) return;
    try {
        fs.writeFileSync(resolve(cwd, file), bytes);
    } catch (error: any) {
        return fail('wget', `${file}: ${error?.message ?? error}`);
    }
    if (!quiet) console.log(`Saved ${bytes.length} bytes to ${file}`);
}
