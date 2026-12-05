// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// config — read and change the configuration of programs (see /rom/lib/config; values live in /etc/<name>.json):
//
//   config [list] [prefix]       every key (starting with prefix) and its value; defaults are marked
//   config get <name.key>        the value (strings as they are, anything else as JSON)
//   config set <name.key> <value>   set a value (read as the key's type)
//   config unset <name.key>      back to the default
//
// Exit codes: 0 success, 1 an error (unknown key, invalid value), 2 a usage error.

import config from 'config';
// Programs define their keys when they are loaded, so load the ones that have keys.
import '/rom/bin/bash';
import '/rom/bin/edit';

const USAGE = `Usage: config [list] [prefix]
       config get <name.key>
       config set <name.key> <value>
       config unset <name.key>
       config --help`;

class UsageError extends Error {}

function show(value: unknown): string {
    return typeof value === 'string' ? value : JSON.stringify(value);
}

function run(args: string[]): void {
    let [command, ...rest] = args;
    if (command === undefined || command === 'list') {
        if (rest.length > 1) throw new UsageError('list takes at most one prefix');
        let entries = config.list(rest[0] ?? '');
        if (rest[0] !== undefined && entries.length === 0) throw new Error(`no key starts with '${rest[0]}'`);
        for (let entry of entries) {
            console.log(`${entry.path} = ${JSON.stringify(entry.value)}${entry.isSet ? '' : ' (default)'}`);
        }
        return;
    }
    if (command === 'get') {
        if (rest.length !== 1) throw new UsageError('get takes a key');
        console.log(show(config.get(rest[0]!)));
    } else if (command === 'set') {
        if (rest.length < 2) throw new UsageError('set takes a key and a value');
        let path = rest[0]!;
        config.set(path, config.parse(path, rest.slice(1).join(' ')));
    } else if (command === 'unset') {
        if (rest.length !== 1) throw new UsageError('unset takes a key');
        config.unset(rest[0]!);
    } else {
        throw new UsageError(`unknown command '${command}'`);
    }
}

export function main(args: string[]): void {
    if (args.includes('--help') || args.includes('-h')) {
        console.log(USAGE);
        return;
    }
    try {
        run(args);
    } catch (error: any) {
        if (error instanceof UsageError) {
            console.error(`config: ${error.message}\n${USAGE}`);
            process.exitCode = 2;
        } else {
            console.error(`config: ${error?.message ?? error}`);
            process.exitCode = 1;
        }
    }
}
