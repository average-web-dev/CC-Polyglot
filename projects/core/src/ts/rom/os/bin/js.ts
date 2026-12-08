// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// js — a JavaScript REPL, like `node` without arguments (#3, #42):
//
//   > 1 + 1                     2  (the result, util.inspect'ed, coloured on a colour terminal; also in `_`)
//   > let fs = require('fs')    declarations stay for the next lines (in the REPL's own scope, not as globals)
//   > Math.fl<Tab>              completes names, properties and module names in require('…
//   > function f() {            an unfinished line goes on at `... `
//   .help / .break / .clear / .load / .save / .exit
//
// The evaluation is internal/repl's: every input runs as a function, so it may call blocking APIs; a promise result is
// waited for and its value shown. The input runs in a thread of its own, so Ctrl+C stops it where it blocks (a
// `sleep`, a peripheral call, a pending promise) and returns to the prompt; code that never blocks (`while (true) {}`)
// cannot be interrupted, as input only arrives between the computer's events. History is kept in ~/.js_history.

import fs from 'fs';
import os from 'os';
import parallel from 'parallel';
import asyncMod from 'async';
import readline from 'readline';
import util from 'util';
import { Key } from '/rom/lib/tty';
import { resolve } from '/rom/lib/resolve';
import { Repl, isIncomplete } from '/rom/lib/internal/repl';

export const command = util.defineCommand({
    name: 'js',
    description: 'A JavaScript REPL, like `node` without arguments: results are shown (and kept in `_`), Tab '
        + 'completes, `.help` lists the commands, Ctrl+C interrupts, Ctrl+D exits.',
});

const HELP = [
    '.break    Leave an unfinished input',
    '.clear    Forget every variable',
    '.exit     Exit the REPL',
    '.help     Print this help',
    '.load     Run a file in the REPL: .load <file>',
    '.save     Save the inputs of this session to a file: .save <file>',
    '',
    'Press Ctrl+C to abort the current input or a running one, Ctrl+D to exit.',
].join('\n');

const HISTORY_SIZE = 100;

type Outcome = { value: unknown } | { error: unknown } | { interrupted: true };

function isThenable(value: unknown): value is PromiseLike<unknown> {
    return value !== null && (typeof value === 'object' || typeof value === 'function')
        && typeof (value as { then?: unknown }).then === 'function';
}

/** The history file's lines, newest first (as readline keeps them). */
function loadHistory(file: string): string[] {
    try {
        return fs.readFileSync(file, 'utf8').split('\n').filter((line) => line !== '').reverse().slice(0, HISTORY_SIZE);
    } catch {
        return [];
    }
}

export function main(argv: string[]): void {
    command.parse(argv);
    let colors = process.stdout.isTTY && process.stdout.hasColors();
    let show = (value: unknown) => util.inspect(value, { colors, breakLength: process.stdout.columns });
    let repl = new Repl();
    let buffer = '';
    let interrupted = false;
    /** The inputs run in this session, for .save. */
    let session: string[] = [];
    /** Stops the running input, while there is one. */
    let interrupt: (() => void) | undefined;
    let historyFile = resolve(os.homedir(), '.js_history');

    let rl = readline.createInterface({
        input: process.stdin,
        output: process.stdout,
        completer: (line: string) => repl.complete(line),
        history: loadHistory(historyFile),
        historySize: HISTORY_SIZE,
        prompt: '> ',
    });

    rl.on('history', (history: string[]) => {
        try {
            fs.writeFileSync(historyFile, history.slice().reverse().join('\n') + '\n');
        } catch {
            // A read-only home: the history stays in memory.
        }
    });

    let prompt = () => {
        rl.setPrompt(buffer === '' ? '> ' : '... ');
        rl.prompt();
    };

    /** Run an input in a thread of its own, so that Ctrl+C can stop it; a promise result is waited for. */
    let evaluate = (code: string): Outcome => {
        let outcome: Outcome = { interrupted: true };
        let stop!: () => void;
        let stopped = new Promise<void>((done) => { stop = done; });
        interrupt = stop;
        try {
            parallel.waitForAny(() => {
                try {
                    let value = repl.run(code);
                    outcome = { value: isThenable(value) ? asyncMod.unwrap(value) : value };
                } catch (error) {
                    outcome = { error };
                }
            }, () => asyncMod.unwrap(stopped));
        } finally {
            interrupt = undefined;
        }
        return outcome;
    };

    let runInput = (code: string) => {
        session.push(code);
        let outcome = evaluate(code);
        if ('value' in outcome) {
            repl.scope._ = outcome.value;
            console.log(show(outcome.value));
        } else if ('error' in outcome) {
            repl.scope._error = outcome.error;
            console.error('Uncaught ' + show(outcome.error));
        } else {
            console.error('Script execution was interrupted by Ctrl+C');
        }
    };

    let dotCommand = (line: string) => {
        let [name, ...rest] = line.split(/\s+/);
        let file = rest.join(' ');
        switch (name) {
            case '.exit':
                return rl.close();
            case '.help':
                console.log(HELP);
                break;
            case '.break':
                break;
            case '.clear':
                console.log('Clearing context...');
                repl.clear();
                session = [];
                break;
            case '.load': {
                if (file === '') {
                    console.error('Usage: .load <file>');
                    break;
                }
                let code: string;
                try {
                    code = fs.readFileSync(resolve(process.cwd(), file), 'utf8');
                } catch (error: any) {
                    console.error(`Failed to load: ${file}: ${error?.message ?? error}`);
                    break;
                }
                runInput(code.replace(/\n+$/, ''));
                break;
            }
            case '.save':
                if (file === '') {
                    console.error('Usage: .save <file>');
                    break;
                }
                try {
                    fs.writeFileSync(resolve(process.cwd(), file), session.join('\n') + '\n');
                    console.log(`Session saved to: ${file}`);
                } catch (error: any) {
                    console.error(`Failed to save: ${file}: ${error?.message ?? error}`);
                }
                break;
            default:
                console.error(`Invalid REPL keyword: ${name}`);
        }
        prompt();
    };

    rl.on('line', (line: string) => {
        interrupted = false;
        if (buffer === '' && line.trim().startsWith('.')) return dotCommand(line.trim());
        if (line.trim() === '.break') {
            buffer = '';
            return prompt();
        }
        buffer += (buffer === '' ? '' : '\n') + line;
        if (buffer.trim() === '') {
            buffer = '';
            return prompt();
        }
        if (isIncomplete(buffer)) return prompt();

        let code = buffer;
        buffer = '';
        runInput(code);
        prompt();
    });

    rl.on('SIGINT', () => {
        if (interrupt !== undefined) {
            process.stdout.write('^C\n');
            return interrupt();
        }
        let empty = rl.line === '' && buffer === '';
        rl.write(null, { ctrlKey: true, code: Key.KEY_E });
        process.stdout.write('^C\n');
        rl.clearLine();
        buffer = '';
        if (empty) {
            if (interrupted) return rl.close();
            interrupted = true;
            console.log('(To exit, press Ctrl+C again or Ctrl+D or type .exit)');
        }
        prompt();
    });

    rl.on('close', () => process.exit());

    console.log(`Welcome to the JavaScript REPL (Rhino). Type ".help" for more information.`);
    prompt();
}
