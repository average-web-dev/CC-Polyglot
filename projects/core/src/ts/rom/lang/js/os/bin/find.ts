// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// find — walk directories and act on the files that match an expression. Its options are words with one dash, so it
// reads them itself (`command` is its help and completion).

import fs from 'fs';
import { spawnSync } from 'child_process';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail, fileError } from '/rom/lang/js/lib/internal/program';
import { ExitCode } from '/rom/lang/js/lib/internal/constants';

export const command = defineCommand({
    name: 'find',
    description: 'Search directories (default: `.`): find [path…] [expression]. Tests: -name / -iname glob, -path glob, '
        + '-type f|d|c, -empty, -size [+-]n[c|k|M], -newer file. Actions: -print (the default), -delete, '
        + '-exec cmd {} ; or {} +, -prune. Combine with ( ), ! / -not, -a, -o. Options: -maxdepth n, -mindepth n.',
    positionals: [{ name: 'path', variadic: true, complete: 'directory' }],
    examples: ['find /rom -name "*.json"', 'find . -type f -size +1k', 'find . -name "*.log" -delete'],
});

interface Entry {
    /** As printed: below the path given on the command line. */
    name: string;
    path: string;
    stat: FsStats;
    pruned: boolean;
}

type Expression = (entry: Entry) => boolean;

class UsageError extends Error {}

/** A shell glob as a regular expression (`*` and `?` match `/` too, as in find's -path). */
function glob(pattern: string, flags = ''): RegExp {
    let out = '';
    for (let i = 0; i < pattern.length; i++) {
        let c = pattern[i]!;
        if (c === '*') out += '[\\s\\S]*';
        else if (c === '?') out += '[\\s\\S]';
        else if (c === '[' && pattern.indexOf(']', i + 2) > 0) {
            let end = pattern.indexOf(']', i + 2);
            out += '[' + pattern.slice(i + 1, end).replace(/\\/g, '\\\\').replace(/^!/, '^') + ']';
            i = end;
        } else if (c === '\\' && i + 1 < pattern.length) out += '\\' + pattern[++i];
        else out += c.replace(/[.+^${}()|[\]\\]/g, '\\$&');
    }
    return new RegExp(`^${out}$`, flags);
}

const UNITS: Record<string, number> = { c: 1, k: 1024, M: 1024 * 1024, '': 512 };

export function main(argv: string[], cwd: string): void {
    if (argv[0] === '--help' || argv[0] === '-help') {
        command.parse(['--help']);
        return;
    }
    let at = 0;
    let paths: string[] = [];
    while (at < argv.length && !/^(-.|!$|\($)/.test(argv[at]!)) paths.push(argv[at++]!);
    if (paths.length === 0) paths = ['.'];

    let minDepth = 0;
    let maxDepth = Infinity;
    let acts = false;
    let deletes = false;
    /** -exec … + : run once at the end with every name. */
    let batches: { words: string[]; names: string[] }[] = [];

    /** The entries of a directory, or undefined (reported) if it cannot be read, e.g. -exec removed it. */
    let list = (name: string, path: string): string[] | undefined => {
        try {
            return (fs.readdirSync(path) as string[]).sort();
        } catch (error: unknown) {
            fileError('find', name, error);
            return undefined;
        }
    };
    let value = (option: string): string => {
        let word = argv[at++];
        if (word === undefined) throw new UsageError(`missing argument to '${option}'`);
        return word;
    };
    let run = (words: string[]): boolean => {
        let result = spawnSync(words[0]!, words.slice(1), { cwd });
        if (result.error !== undefined) fail('find', `'${words[0]}': No such file or directory`);
        return result.status === 0;
    };

    let primary = (): Expression => {
        let word = argv[at++];
        if (word === undefined) throw new UsageError('expected an expression');
        switch (word) {
            case '!': case '-not': {
                let inner = primary();
                return (entry) => !inner(entry);
            }
            case '(': {
                let inner = or();
                if (argv[at++] !== ')') throw new UsageError("missing ')'");
                return inner;
            }
            case '-name': case '-iname': {
                let re = glob(value(word), word === '-iname' ? 'i' : '');
                return (entry) => re.test(entry.name === '/' ? '/' : entry.name.replace(/\/+$/, '').replace(/^.*\//, ''));
            }
            case '-path': {
                let re = glob(value(word));
                return (entry) => re.test(entry.name);
            }
            case '-type': {
                let type = value(word);
                if (type === 'f') return (entry) => entry.stat.isFile();
                if (type === 'd') return (entry) => entry.stat.isDirectory();
                if (type === 'c') return (entry) => entry.stat.isCharacterDevice();
                throw new UsageError(`unknown argument to -type: ${type}`);
            }
            case '-empty':
                return (entry) => entry.stat.isDirectory() ? list(entry.name, entry.path)?.length === 0 : entry.stat.size === 0;
            case '-size': {
                let spec = value(word);
                let match = /^([+-]?)(\d+)([ckM]?)$/.exec(spec);
                if (match === null) throw new UsageError(`invalid argument to -size: ${spec}`);
                let n = Number(match[2]), unit = UNITS[match[3]!]!;
                // As GNU find: sizes are rounded up to whole units before they are compared.
                return (entry) => {
                    let size = Math.ceil(entry.stat.size / unit);
                    return match![1] === '+' ? size > n : match![1] === '-' ? size < n : size === n;
                };
            }
            case '-newer': {
                let file = value(word);
                let other = fs.statSync(resolve(cwd, file), { throwIfNoEntry: false });
                if (other === undefined) throw new UsageError(`'${file}': No such file or directory`);
                return (entry) => entry.stat.mtimeMs > other!.mtimeMs;
            }
            case '-maxdepth': case '-mindepth': {
                let n = value(word);
                if (!/^\d+$/.test(n)) throw new UsageError(`${word} needs a number, not '${n}'`);
                if (word === '-maxdepth') maxDepth = Number(n); else minDepth = Number(n);
                return () => true;
            }
            case '-true': return () => true;
            case '-false': return () => false;
            case '-print':
                acts = true;
                return (entry) => { console.log(entry.name); return true; };
            case '-prune':
                return (entry) => { entry.pruned = true; return true; };
            case '-delete':
                acts = true;
                deletes = true;
                return (entry) => {
                    if (entry.name === '.') return true;
                    try {
                        if (entry.stat.isDirectory()) fs.rmdirSync(entry.path); else fs.unlinkSync(entry.path);
                        return true;
                    } catch (error: unknown) {
                        fileError('find', entry.name, error);
                        return false;
                    }
                };
            case '-exec': {
                acts = true;
                let words: string[] = [];
                while (true) {
                    let next = value(word);
                    if (next === ';') break;
                    if (next === '+' && words[words.length - 1] === '{}') {
                        words.pop();
                        if (words.length === 0) throw new UsageError('-exec needs a command');
                        let batch = { words, names: [] as string[] };
                        batches.push(batch);
                        return (entry) => { batch.names.push(entry.name); return true; };
                    }
                    words.push(next);
                }
                if (words.length === 0) throw new UsageError('-exec needs a command');
                return (entry) => run(words.map((part) => part.split('{}').join(entry.name)));
            }
            default:
                throw new UsageError(`unknown predicate '${word}'`);
        }
    };
    let and = (): Expression => {
        let left = primary();
        while (at < argv.length && argv[at] !== '-o' && argv[at] !== '-or' && argv[at] !== ')') {
            if (argv[at] === '-a' || argv[at] === '-and') at++;
            let first = left, right = primary();
            left = (entry) => first(entry) && right(entry);
        }
        return left;
    };
    let or = (): Expression => {
        let left = and();
        while (argv[at] === '-o' || argv[at] === '-or') {
            at++;
            let first = left, right = and();
            left = (entry) => first(entry) || right(entry);
        }
        return left;
    };

    let expression: Expression = () => true;
    try {
        if (at < argv.length) {
            expression = or();
            if (at < argv.length) throw new UsageError(`unexpected '${argv[at]}'`);
        }
    } catch (error: unknown) {
        if (!(error instanceof UsageError)) throw error;
        return fail('find', error.message, ExitCode.USAGE);
    }

    let walk = (name: string, path: string, depth: number) => {
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) return fail('find', `'${name}': No such file or directory`);
        let entry: Entry = { name, path, stat, pruned: false };
        let visit = () => {
            if (depth >= minDepth && expression(entry) && !acts) console.log(name);
        };
        // -delete works from the bottom up, so that directories are empty when their turn comes.
        if (!deletes) visit();
        if (stat.isDirectory() && depth < maxDepth && !entry.pruned) {
            for (let child of list(name, path) ?? []) {
                walk(name.replace(/\/$/, '') + '/' + child, resolve(path, child), depth + 1);
            }
        }
        if (deletes) visit();
    };
    for (let name of paths) walk(name, resolve(cwd, name), 0);
    for (let batch of batches) {
        if (batch.names.length > 0 && !run(batch.words.concat(batch.names))) process.exitCode = 1;
    }
}
