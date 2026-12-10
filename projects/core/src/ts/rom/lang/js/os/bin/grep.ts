// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// grep — print the lines that match a pattern (a JavaScript regular expression), from files or stdin.
// Exit status: 0 a line matched, 1 none did, 2 an error.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { eachLine, errorReason, shortAliases } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'grep',
    description: 'Print the lines of the files (or of stdin) that match a pattern, a JavaScript regular expression.',
    options: {
        regexp: { type: 'string', short: 'e', multiple: true, placeholder: 'pattern', description: 'A pattern (may be repeated; then all arguments are files)' },
        'ignore-case': { short: 'i', description: 'Ignore upper / lower case' },
        'invert-match': { short: 'v', description: 'Print the lines that do not match' },
        'word-regexp': { short: 'w', description: 'Match whole words only' },
        'line-regexp': { short: 'x', description: 'Match whole lines only' },
        'extended-regexp': { short: 'E', description: 'The pattern is a regular expression (always the case)' },
        'fixed-strings': { short: 'F', description: 'The pattern is plain text' },
        'line-number': { short: 'n', description: 'Prefix each line with its number' },
        'with-filename': { short: 'H', description: 'Prefix each line with its file' },
        'no-filename': { short: 'h', description: 'Never prefix lines with their file' },
        'only-matching': { short: 'o', description: 'Print only the matching parts, one per line' },
        count: { short: 'c', description: 'Print only the number of matching lines' },
        'files-with-matches': { short: 'l', description: 'Print only the names of files with a match' },
        'files-without-match': { short: 'L', description: 'Print only the names of files without one' },
        'max-count': { type: 'integer', short: 'm', min: 0, placeholder: 'n', description: 'Stop a file after n matching lines' },
        quiet: { short: 'q', description: 'Print nothing; the status says whether a line matched' },
        'no-messages': { short: 's', description: 'Do not report files that cannot be read' },
        recursive: { short: 'r', description: 'Search the files of directories too (default: `.`)' },
        'after-context': { type: 'integer', short: 'A', min: 0, placeholder: 'n', description: 'Print n lines after each match' },
        'before-context': { type: 'integer', short: 'B', min: 0, placeholder: 'n', description: 'Print n lines before each match' },
        context: { type: 'integer', short: 'C', min: 0, placeholder: 'n', description: 'Print n lines before and after each match' },
    },
    positionals: [
        { name: 'pattern', description: 'What to look for' },
        { name: 'file', variadic: true, description: 'Files (default: stdin; `-`: stdin)', complete: 'file' },
    ],
    examples: ['grep -n main /rom/lang/js/bin/bash.js', 'ls /rom/lang/js/os/bin | grep -v s', 'grep -ri todo /home'],
});

const STDIN = '(standard input)';

export function main(argv: string[], cwd: string): void {
    let args = command.parse(shortAliases(argv, { R: 'r' }));
    let patterns: string[] = args.get('regexp') ?? [];
    let files: string[] = args.positionals.file;
    let first: string | undefined = args.positionals.pattern;
    if (patterns.length === 0) {
        if (first === undefined) return command.fail('missing argument <pattern>');
        patterns = [first];
    } else if (first !== undefined) {
        files = [first, ...files];
    }

    let expressions: RegExp[];
    try {
        expressions = patterns.map((pattern) => {
            if (args.get('fixed-strings')) pattern = pattern.replace(/[.*+?^${}()|[\]\\/]/g, '\\$&');
            if (args.get('line-regexp')) pattern = `^(?:${pattern})$`;
            return new RegExp(pattern, args.get('ignore-case') ? 'gi' : 'g');
        });
    } catch (error: unknown) {
        console.error(`grep: ${(error as Error).message}`);
        process.exitCode = 2;
        return;
    }

    let words = args.get('word-regexp');
    /** The matches in `line`, in order; `all` false stops at the first. */
    let matchesIn = (line: string, all: boolean): { index: number; text: string }[] => {
        let found: { index: number; text: string }[] = [];
        for (let re of expressions) {
            re.lastIndex = 0;
            let match: RegExpExecArray | null;
            while ((match = re.exec(line)) !== null) {
                let end = match.index + match[0].length;
                let whole = !words || !/\w/.test(line.charAt(match.index - 1)) && !/\w/.test(line.charAt(end));
                if (whole) {
                    found.push({ index: match.index, text: match[0] });
                    if (!all) return found;
                }
                // Try again one on: after an empty match, or inside a word.
                if (!whole || end === match.index) re.lastIndex = match.index + 1;
                if (re.lastIndex > line.length) break;
            }
        }
        // Of the matches of several patterns that overlap, only the first (and longest) counts.
        let end = 0;
        return found.sort((a, b) => a.index - b.index || b.text.length - a.text.length).filter((match) => {
            if (match.index < end) return false;
            end = match.index + match.text.length;
            return true;
        });
    };

    let recursive = args.get('recursive');
    // `grep -r pattern` searches the working directory and names the files without a `./`.
    let here = files.length === 0 && recursive;
    if (files.length === 0) files = recursive ? ['.'] : ['-'];
    let invert = args.get('invert-match');
    let quiet = args.get('quiet');
    let listing = args.get('files-with-matches') || args.get('files-without-match');
    let max = args.get('max-count') ?? Infinity;
    let before = args.get('before-context') ?? args.get('context') ?? 0;
    let after = args.get('after-context') ?? args.get('context') ?? 0;
    let label = !args.get('no-filename') && (args.get('with-filename') || files.length > 1 || recursive);
    let matched = false;
    let failed = false;
    let done = false;
    /** Whether a context group was printed (the next one is separated by `--`). */
    let grouped = false;

    let report = (message: string) => {
        if (!args.get('no-messages')) console.error(`grep: ${message}`);
        failed = true;
    };

    let search = (name: string, file: string) => {
        let count = 0;
        let number = 0;
        let unreadable = false;
        let held: { number: number; line: string }[] = [];
        let trailing = 0;
        let last = 0;
        let print = (at: number, line: string, mark: string) => {
            if ((before > 0 || after > 0) && grouped && (last === 0 || at > last + 1)) console.log('--');
            grouped = true;
            last = at;
            process.stdout.write((label ? name + mark : '') + (args.get('line-number') ? at + mark : '') + line + '\n');
        };
        if (max > 0) {
            eachLine('grep', file, cwd, (line) => {
                number++;
                let found = count < max ? matchesIn(line, args.get('only-matching') && !invert) : [];
                if (count < max && (found.length > 0) !== invert) {
                    count++;
                    matched = true;
                    if (quiet) { done = true; return false; }
                    if (listing) return false;
                    if (!args.get('count')) {
                        for (let entry of held) print(entry.number, entry.line, '-');
                        held = [];
                        if (!args.get('only-matching')) print(number, line, ':');
                        else for (let part of found) if (part.text !== '') print(number, part.text, ':');
                        trailing = after;
                    }
                } else if (!args.get('count') && !listing && !quiet) {
                    if (trailing > 0) {
                        trailing--;
                        print(number, line, '-');
                    } else if (before > 0) {
                        held.push({ number, line });
                        if (held.length > before) held.shift();
                    }
                }
                return count < max || trailing > 0;
            }, (error) => {
                unreadable = true;
                report(`${name}: ${errorReason(error)}`);
            });
        }
        if (quiet || unreadable) return;
        if (listing) {
            if ((count > 0) === !args.get('files-without-match')) console.log(name);
        } else if (args.get('count')) {
            console.log((label ? `${name}:` : '') + count);
        }
    };

    let visit = (name: string, path: string) => {
        if (done) return;
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) {
            report(`${name}: No such file or directory`);
        } else if (stat.isDirectory()) {
            if (!recursive) return report(`${name}: Is a directory`);
            let entries: string[];
            try {
                entries = (fs.readdirSync(path) as string[]).sort();
            } catch (error: unknown) {
                return report(`${name}: ${errorReason(error)}`);
            }
            for (let entry of entries) {
                visit(name === '' ? entry : name.replace(/\/$/, '') + '/' + entry, path.replace(/\/$/, '') + '/' + entry);
            }
        } else {
            search(name, path);
        }
    };

    for (let file of files) {
        if (done) break;
        if (file === '-') search(STDIN, '-');
        else visit(here ? '' : file, resolve(cwd, file));
    }
    // With -q a match is a success whatever else went wrong, as in GNU grep.
    process.exitCode = quiet && matched ? 0 : failed ? 2 : matched ? 0 : 1;
}
