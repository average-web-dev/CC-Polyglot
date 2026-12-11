// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The /promises forms, the web globals and Node-style modules.
import * as fsp from 'fs/promises';
import fs from 'fs';
import { spawnSync } from 'child_process';
import readline from 'readline/promises';
import path from 'path';

export async function main(argv: string[], cwd: string): Promise<void> {
    let response = await fetch('https://example.com/data.json', { headers: { accept: 'application/json' } });
    let data: unknown = await response.json();
    let file = path.join(cwd, 'data.json');
    await fsp.writeFile(file, JSON.stringify(data));
    let bytes: Uint8Array = fs.readFileSync(file);
    console.log(bytes.toHex(), new TextDecoder().decode(bytes), btoa('x'));

    let rl = readline.createInterface({ input: process.stdin, output: process.stdout });
    let answer: string = await rl.question('Name? ');
    rl.close();

    let ls = spawnSync('ls', [cwd, ...argv]);
    console.log(answer, ls.status);

    let controller = new AbortController();
    setTimeout(() => controller.abort(), 100);
    let url = new URL('/x?y=1', 'https://example.com');
    console.log(url.searchParams.get('y'), structuredClone({ a: 1 }));

    // The ES2024 library: GraalJS has all of it.
    let groups = Object.groupBy(argv, (arg) => (arg.startsWith('-') ? 'options' : 'words'));
    console.log(argv.at(-1), Object.hasOwn(groups, 'words'), 'a-b'.replaceAll('-', ' '), 'x'.isWellFormed());
}
