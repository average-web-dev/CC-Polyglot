// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// config — read and change the configuration of programs (see /rom/lang/js/lib/config; values live in /etc/<name>.json):
//
//   config [list] [prefix]       every key (starting with prefix) and its value; defaults are marked
//   config get <name.key>        the value (strings as they are, anything else as JSON)
//   config set <name.key> <value>   set a value (read as the key's type)
//   config unset <name.key>      back to the default
//
// A key of a program that has not run since the boot has no schema yet: it is read and stored as JSON (else text)
// without validation, with a warning; the program checks it when it defines the key. `--` ends the options, so that
// a value may start with a dash: `config set demo.name -- -h`.
//
// Exit codes: 0 success, 1 an error (unknown key, invalid value), 2 a usage error.

import config from 'config';
import { defineCommand } from 'util';
// Programs define their keys when they are loaded, so load the ones that have keys.
import '/rom/lang/js/lib/internal/shell/settings';
import '/rom/lang/js/bin/edit';
import '/rom/lang/js/lib/internal/net';
import '/rom/lang/js/lib/internal/gps';

const keys = (partial: string) => config.list().map((entry) => entry.path).filter((path) => path.startsWith(partial));
const key = { name: 'key', required: true, placeholder: 'name.key', complete: keys } as const;

export const command = defineCommand({
    name: 'config',
    description: 'Read and change the configuration of programs (values live in /etc/<name>.json). Without a command: '
        + 'list. Use -- before a value that starts with a dash.',
    subcommands: {
        list: defineCommand({
            description: 'Every key (starting with the prefix) and its value; defaults are marked',
            positionals: [{ name: 'prefix', complete: keys }],
        }),
        get: defineCommand({ description: 'Print a value (strings as they are, anything else as JSON)', positionals: [key] }),
        set: defineCommand({
            description: 'Set a value (read as the key\'s type)',
            positionals: [key, { name: 'value', required: true, variadic: true, complete: () => [] }],
        }),
        unset: defineCommand({ description: 'Back to the default', positionals: [key] }),
    },
    examples: ['config list bash', 'config get motd.enabled', 'config set motd.enabled false', 'config unset edit.tabSize'],
});

function show(value: unknown): string {
    return typeof value === 'string' ? value : JSON.stringify(value);
}

/** Whether the configuration of `path` has a schema in this boot. */
function isDefined(path: string): boolean {
    return config.names().includes(path.split('.')[0]!);
}

function run(args: Args<typeof command.definition>): void {
    let sub = args.subcommand;
    if (sub === undefined || sub.name === 'list') {
        let prefix: string | undefined = sub?.name === 'list' ? sub.args.positionals.prefix : undefined;
        let entries = config.list(prefix ?? '');
        // A configuration this process has no schema for (on GraalJS every program defines its own): what is stored.
        if (entries.length === 0 && prefix !== undefined && prefix.includes('.') && !isDefined(prefix)) {
            let name = prefix.slice(0, prefix.indexOf('.'));
            let paths = config.rawKeys(name).map((key) => `${name}.${key}`).filter((path) => path.startsWith(prefix));
            for (let path of paths) console.log(`${path} = ${JSON.stringify(config.rawGet(path))}`);
            if (paths.length > 0) return;
        }
        if (prefix !== undefined && entries.length === 0) throw new Error(`no key starts with '${prefix}'`);
        for (let entry of entries) {
            console.log(`${entry.path} = ${JSON.stringify(entry.value)}${entry.isSet ? '' : ' (default)'}`);
        }
        return;
    }
    if (sub.name === 'get') {
        let path: string = sub.args.positionals.key;
        if (isDefined(path)) console.log(show(config.get(path)));
        else {
            let value = config.rawGet(path);
            if (value === undefined) throw new Error(`${path}: unknown key`);
            console.log(show(value));
        }
    } else if (sub.name === 'set') {
        let path: string = sub.args.positionals.key;
        let text = (sub.args.positionals.value as string[]).join(' ');
        if (isDefined(path)) config.set(path, config.parse(path, text));
        else {
            let value: unknown = text;
            try { value = JSON.parse(text); } catch { /* plain text */ }
            config.rawSet(path, value);
            console.error(`config: ${path}: not defined in this boot, stored without validation`);
        }
    } else if (sub.name === 'unset') {
        let path: string = sub.args.positionals.key;
        if (isDefined(path)) config.unset(path);
        else config.rawUnset(path);
    }
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    try {
        run(args);
    } catch (error: any) {
        console.error(`config: ${error?.message ?? error}`);
        process.exitCode = 1;
    }
}
