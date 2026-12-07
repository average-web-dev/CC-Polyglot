// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// curl [options] <url> — transfer a URL and print the body.
//
//   -X method   the request method (POST with -d, else GET)
//   -H header   a request header, `Name: value` (repeatable)
//   -d data     the request body
//   -o file     write the body to a file instead of printing it
//   -i          print the status line and the headers first
//   -L          follow redirects (otherwise a redirect is the answer)
//   -f          fail (exit code 22) on an HTTP error status
//   -s          silent: no error messages
//
// Exit codes: 0 done, 1 the request failed, 2 wrong usage, 22 HTTP error with -f.

import fs from 'fs';
import { unwrap } from 'async';
import { resolve } from '/rom/lib/resolve';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: curl [-X method] [-H header]... [-d data] [-o file] [-i] [-L] [-f] [-s] <url>';

export function main(args: string[], cwd: string): void {
    if (wantsHelp(args, USAGE)) return;
    let method: string | undefined;
    let headers = new Headers();
    let body: string | undefined;
    let output: string | undefined;
    let include = false, follow = false, failOnError = false, silent = false;
    let url: string | undefined;

    let value = (i: number, option: string): string | undefined => {
        if (args[i] === undefined) usageError(USAGE, `${option} needs a value`, 'curl');
        return args[i];
    };
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        switch (arg) {
            case '-X': method = value(++i, arg); if (method === undefined) return; break;
            case '-d': body = value(++i, arg); if (body === undefined) return; break;
            case '-o': output = value(++i, arg); if (output === undefined) return; break;
            case '-H': {
                let header = value(++i, arg);
                if (header === undefined) return;
                let colon = header.indexOf(':');
                if (colon <= 0) return usageError(USAGE, `${header}: not a header (Name: value)`, 'curl');
                headers.append(header.slice(0, colon).trim(), header.slice(colon + 1).trim());
                break;
            }
            case '-i': include = true; break;
            case '-L': follow = true; break;
            case '-f': failOnError = true; break;
            case '-s': silent = true; break;
            default:
                if (arg.startsWith('-') && arg.length > 1) return usageError(USAGE, `unknown option ${arg}`, 'curl');
                if (url !== undefined) return usageError(USAGE, 'too many arguments', 'curl');
                url = arg;
        }
    }
    if (url === undefined) return usageError(USAGE);

    let report = (message: string) => {
        if (!silent) fail('curl', message); else process.exitCode = 1;
    };
    let response: Response;
    let bytes: Uint8Array;
    try {
        response = unwrap(fetch(url, {
            method: method ?? (body !== undefined ? 'POST' : 'GET'), headers, body, redirect: follow ? 'follow' : 'manual',
        })) as Response;
        bytes = unwrap(response.bytes()) as Uint8Array;
    } catch (error: any) {
        return report(`${url}: ${error?.cause?.message ?? error?.message ?? error}`);
    }

    // -f: an HTTP error is the failure, not an answer: no headers, no body.
    if (failOnError && !response.ok) {
        if (!silent) console.error(`curl: ${url}: ${response.status} ${response.statusText}`.replace(/\s+$/, ''));
        process.exitCode = 22;
        return;
    }
    if (include) {
        console.log(`HTTP ${response.status} ${response.statusText}`.replace(/\s+$/, ''));
        response.headers.forEach((headerValue, name) => console.log(`${name}: ${headerValue}`));
        console.log('');
    }
    if (output !== undefined) {
        try {
            fs.writeFileSync(resolve(cwd, output), bytes);
        } catch (error: any) {
            return report(`${output}: ${error?.message ?? error}`);
        }
    } else {
        // The bytes as they are: a body is not necessarily text.
        process.stdout.write(bytes);
    }
}
