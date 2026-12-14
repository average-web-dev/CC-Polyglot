// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// /rom/bin/bash.ts — the shell.
//
//   bash                       the interactive shell on this program's TTY (the OS runs one per console)
//   bash -c "<line>" [args…]   run one command line ($1… = args) and exit with its status (child_process.exec)
//   bash <file> [args…]        run a script, line by line
//
// The command language, pipelines, redirects, builtins and job control are in /rom/lib/internal/shell; Tab completion
// uses the programs' `command` metadata (util.defineCommand).
//
// Exports: main(args); run(program, ...args) — run a program like a command (its status: getExitCode()); start() —
// the interactive prompt (a readline interface; the shell lives on in its listeners); getCwd() / setCwd(p).

import readline from 'readline';
import { defineCommand } from 'util';
import fs from 'fs';
import system from 'system';
import { Key } from '/rom/lib/tty';
import * as tty from '/rom/lib/internal/tty';
import { programNames } from '/rom/lib/internal/path';
import { Shell } from '/rom/lib/internal/shell/shell';
import { builtins, setCompletionShell } from '/rom/lib/internal/shell/builtins';
import { completionPoint, quote } from '/rom/lib/internal/shell/syntax';
import { completionAt, completionOf } from '/rom/lib/internal/shell/metadata';
import { completeKind } from '/rom/lib/internal/completion';
import { setting, motdConfig } from '/rom/lib/internal/shell/settings';
import { motdText } from '/rom/lib/internal/shell/motd';
import { styleText } from 'util';
import { BASH, ExitCode } from '/rom/lib/internal/constants';
import { persistHistory } from '/rom/lib/internal/history';
import { resolve } from '/rom/lib/resolve';
import os from 'os';

export const command = defineCommand({
    name: 'bash',
    description: 'The shell: runs command lines (pipes, redirects, &&, ||, ;, &, quoting, globs, $VARS), builtins and '
        + 'programs, with job control. Without arguments it is interactive; see `help` for the builtins.',
    options: {
        command: { type: 'string', short: 'c', placeholder: 'line', description: 'Run this command line and exit' },
    },
    positionals: [
        { name: 'script', description: 'A file of commands to run', complete: 'file' },
        { name: 'args', variadic: true, passthrough: true, description: 'The script\'s $1, $2, … (with -c: $0, $1, …)' },
    ],
    examples: ['bash -c "ls /rom | grep bin"', 'bash setup.sh'],
});

let lastExitCode = 0;
/** The shell of this program (bash.run uses one too). */
let shell: Shell | undefined;

export function getCwd(): string { return process.cwd(); }
export function setCwd(p: string) { process.chdir(p); }
/** The status of the last command run by run() or the shell. */
export function getExitCode(): number { return shell?.lastStatus ?? lastExitCode; }

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let line = args.get('command');
    if (line !== undefined) {
        // As in bash: `bash -c line name a b` runs line with $0 = name, $1 = a, …
        let [name, ...positional] = args.rest;
        shell = new Shell({ interactive: false, name, positional });
        process.exitCode = shell.run(line);
        return;
    }
    let script = args.positionals.script;
    if (script !== undefined) {
        let path = script.startsWith('/') ? script : process.cwd().replace(/\/$/, '') + '/' + script;
        if (!fs.existsSync(path) || fs.statSync(path).isDirectory()) {
            console.error(`bash: ${script}: No such file or directory`);
            process.exitCode = ExitCode.NOT_FOUND;
            return;
        }
        shell = new Shell({ interactive: false, name: script, positional: args.positionals.args });
        process.exitCode = shell.source(path, []);
        return;
    }
    start();
}

/**
 * Run a program like a command line of words (no expansion): its status is getExitCode(). Returns false only if the
 * program was not found.
 */
export function run(program: string, ...args: string[]): boolean {
    let runner = new Shell({ interactive: false });
    let status = runner.run([program, ...args].map(quote).join(' '));
    lastExitCode = status;
    shell = runner;
    return status !== ExitCode.NOT_FOUND;
}

// ── Tab completion ───────────────────────────────────────────────────────────────

/** Command names: builtins, aliases and the programs on PATH. */
function completeCommandName(prefix: string): string[] {
    let names = new Set<string>([...Object.keys(builtins), ...Object.keys(setting('aliases')), ...programNames()]);
    return [...names].filter((name) => name.startsWith(prefix)).sort();
}

function absolute(path: string): string {
    return path.startsWith('/') ? path : process.cwd().replace(/\/$/, '') + '/' + path;
}

/**
 * readline completer: the command name, a redirect's file, or a program's arguments from its `command` metadata
 * (files for a program without one; a promise when the program runs in completion mode). Names are quoted as the
 * line needs them; a single complete candidate gets a trailing space.
 */
export function completer(line: string): [string[], string] | Promise<[string[], string]> {
    let point = completionPoint(line);
    let ctx = { cwd: process.cwd(), showHidden: setting('autocompleteHidden') };
    let candidates: string[] | Promise<string[]>;
    if (point.redirect) {
        candidates = completeKind('file', point.partial, { ...ctx, words: [] });
    } else if (point.words.length === 0) {
        candidates = point.partial.includes('/')
            ? completeKind('program', point.partial, { ...ctx, words: [] })
            : completeCommandName(point.partial);
    } else {
        let name = point.words[0]!;
        let builtin = builtins[name];
        let metadata = builtin !== undefined ? builtin.command
            : name.includes('/') ? completionAt(absolute(name)) : completionOf((setting('aliases')[name] ?? name).split(' ')[0]!);
        candidates = metadata !== undefined
            ? metadata.complete(point.words.slice(1), point.partial, ctx)
            : completeKind('file', point.partial, { ...ctx, words: point.words.slice(1) });
    }
    if (Array.isArray(candidates)) return forReadline(point, candidates);
    return candidates.then((list) => forReadline(point, list));
}

/** The candidates as readline shows them. */
function forReadline(point: ReturnType<typeof completionPoint>, candidates: string[]): [string[], string] {
    let completeOn = point.raw;
    let shown = candidates.map((candidate) => quote(candidate));
    // Plain paths: list the names in the directory, and complete only the last part.
    let slash = point.partial.lastIndexOf('/');
    if (slash >= 0 && point.raw === point.partial && candidates.every((c) => c.startsWith(point.partial.slice(0, slash + 1)))) {
        completeOn = point.partial.slice(slash + 1);
        shown = shown.map((candidate) => candidate.slice(slash + 1));
    }
    if (shown.length === 1 && !/[/=]$/.test(shown[0]!)) shown[0] += ' ';
    return [shown, completeOn];
}

// ── The interactive shell ────────────────────────────────────────────────────────

/** The prompt: cwd in lime, `$` in light grey (ANSI styles; ignored on monochrome terminals). */
function makePrompt(): string {
    return styleText('greenBright', process.cwd()) + ' ' + styleText('white', '$') + ' ';
}

/** $HISTFILE (an empty one keeps the history in memory only), else ~/.bash_history. */
function historyFile(): string | null {
    let file = process.env.HISTFILE;
    if (file === undefined) return resolve(os.homedir(), '.bash_history');
    return file === '' ? null : resolve(process.cwd(), file);
}

/** The message of the day (motd.enabled). */
function showMotd(): void {
    let enabled = true;
    try { enabled = motdConfig.get('enabled'); } catch { /* defaults */ }
    if (!enabled) return;
    let text = motdText();
    if (text !== undefined) console.log(styleText('yellow', text));
}

/**
 * Start the interactive shell: a readline interface on process.stdin/stdout with history, line editing and Tab
 * completion. Returns at once; the shell lives on in the interface's listeners. Ctrl+C clears the line, Ctrl+D on an
 * empty line or `exit` closes the shell.
 */
export function start(): void {
    let sh = shell = new Shell({ interactive: true, aliases: () => setting('aliases') });
    setCompletionShell(sh);
    let rl = readline.createInterface({
        input: process.stdin,
        output: process.stdout,
        completer,
        prompt: makePrompt(),
    });
    sh.history = persistHistory(rl, {
        file: historyFile(),
        size: setting('historySize'),
        fileSize: setting('historyFileSize'),
        ignoreSpace: true,
    });

    function prompt(): void {
        sh.notify();
        // Start the prompt on a fresh row if a program left the cursor mid-line.
        if (tty.cursorColumn() > 0) process.stdout.write('\n');
        rl.setPrompt(makePrompt());
        rl.prompt();
    }

    rl.on('line', (input: string) => {
        // The commands own the terminal while they run; the prompt comes back when they ended (or stopped).
        rl.pause();
        try {
            sh.run(input);
        } catch (e) {
            console.error(tty.formatError(BASH + '.js', e));
        }
        if (sh.exitRequested) {
            rl.close();
            process.stdout.write(tty.CSI.hideCursor);
            process.exitCode = sh.lastStatus;
            return;
        }
        if (!rl.closed) prompt();
    });

    let interrupt = () => {
        // Like bash: show ^C, drop the line and start a new prompt.
        rl.write(null, { ctrlKey: true, code: Key.KEY_E });
        process.stdout.write('^C');
        rl.clearLine();
        rl.historyIndex = -1;
        prompt();
    };
    rl.on('SIGINT', interrupt);
    // An interactive shell outlives SIGINT (the terminate button at its prompt) and ignores SIGTSTP and SIGQUIT, as bash
    // does; Ctrl+C and Ctrl+Z reach the programs it runs in the foreground instead. Ctrl+C stops a `wait`.
    process.on('SIGINT', () => {
        if (sh.interruptWait !== null) { sh.interruptWait(); return; }
        if (!rl.closed) interrupt();
    });
    process.on('SIGTSTP', () => { /* ignored */ });
    process.on('SIGQUIT', () => { /* ignored */ });

    // A promise rejected without a handler fails the program that created it (and is printed like any program error).
    // Rejections nobody owns anymore — the program already returned, or shell-level code — arrive here.
    let onRejection = (error: Error) => console.error(tty.formatError('<promise>', error));
    system.on('unhandled_rejection', onRejection);
    rl.on('close', () => {
        system.off('unhandled_rejection', onRejection);
        sh.hangUp();
    });

    showMotd();
    prompt();
}
