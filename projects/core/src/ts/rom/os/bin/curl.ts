// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// curl [options] <url> — transfer a URL and print the body. Exit codes: 0 done, 1 the request failed, 2 wrong usage,
// 22 HTTP error with -f.

import fs from 'fs';
import { resolve } from '/rom/lib/resolve';
import { defineCommand } from 'util';
import { fail } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'curl',
    description: 'Transfer a URL and print the body. Exit code 1 if the request failed, 22 for an HTTP error with -f.',
    options: {
        request: { short: 'X', type: 'string', placeholder: 'method', description: 'The request method (POST with -d, else GET)' },
        header: { short: 'H', type: 'string', multiple: true, placeholder: 'header', description: 'A request header, `Name: value`' },
        data: { short: 'd', type: 'string', description: 'The request body' },
        output: { short: 'o', type: 'string', placeholder: 'file', complete: 'file', description: 'Write the body to a file' },
        include: { short: 'i', description: 'Print the status line and the headers first' },
        location: { short: 'L', description: 'Follow redirects (otherwise a redirect is the answer)' },
        fail: { short: 'f', description: 'Fail (exit code 22) on an HTTP error status' },
        silent: { short: 's', description: 'No error messages' },
    },
    positionals: [{ name: 'url', required: true, complete: () => [] }],
    examples: ['curl https://example.com', 'curl -X PUT -H "X-Test: yes" -d payload https://example.com/info'],
});

export async function main(argv: string[], cwd: string): Promise<void> {
    let args = command.parse(argv);
    let method = args.get('request') as string | undefined;
    let headers = new Headers();
    let body = args.get('data') as string | undefined;
    let output = args.get('output') as string | undefined;
    let include = args.get('include') as boolean, follow = args.get('location') as boolean;
    let failOnError = args.get('fail') as boolean, silent = args.get('silent') as boolean;
    let url: string = args.positionals.url;
    for (let header of args.get('header') as string[]) {
        let colon = header.indexOf(':');
        if (colon <= 0) return command.fail(`${header}: not a header (Name: value)`);
        headers.append(header.slice(0, colon).trim(), header.slice(colon + 1).trim());
    }


    let report = (message: string) => {
        if (!silent) fail('curl', message); else process.exitCode = 1;
    };
    // No try / catch around the awaits: Rhino loses the catch binding in the generator Babel makes of `async` code.
    let outcome = await fetch(url, {
        method: method ?? (body !== undefined ? 'POST' : 'GET'), headers, body, redirect: follow ? 'follow' : 'manual',
    }).then(async (answer) => ({ response: answer, bytes: await answer.bytes() }))
        .catch((error: any) => ({ error: `${url}: ${error?.cause?.message ?? error?.message ?? error}` }));
    if ('error' in outcome) return report(outcome.error);
    let { response, bytes } = outcome;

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
        let failure = writeOut(resolve(cwd, output), bytes);
        if (failure !== undefined) return report(`${output}: ${failure}`);
    } else {
        // The bytes as they are: a body is not necessarily text.
        process.stdout.write(bytes);
    }
}

/** Write the body to `path`; the error message if that failed. */
function writeOut(path: string, bytes: Uint8Array): string | undefined {
    try {
        fs.writeFileSync(path, bytes);
        return undefined;
    } catch (error: any) {
        return String(error?.message ?? error);
    }
}
