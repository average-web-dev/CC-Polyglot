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
// cannot be interrupted, as input only arrives between the computer's events. Programs the input started are ended
// first (their supervisors run in its thread). Lines typed while an input runs wait for it (type-ahead); Ctrl+C drops
// them. History is kept in ~/.js_history.

import fs from 'fs';
import os from 'os';
import parallel from 'parallel';
import asyncMod from 'async';
import readline from 'readline';
import system from 'system';
import util from 'util';
import { Key } from '/rom/lib/tty';
import { resolve } from '/rom/lib/resolve';
import { Repl, isIncomplete } from '/rom/lib/internal/repl';
import { GRAAL } from '/rom/lib/internal/engine';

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
/** How long the programs an interrupted input started get to end, per signal. */
const CHILD_GRACE_TICKS = 20;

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

/** The programs the REPL itself started (ppid = its pid). */
function childPids(): number[] {
    return system.processes().filter((p) => p.ppid === process.pid).map((p) => p.pid);
}

/**
 * End the programs an input started (child_process.run, execSync, spawnSync, …), before its thread is stopped: their
 * supervisors run in that thread and must see them end to clean up. SIGINT first, then SIGKILL; leaves `before` alone.
 */
function endChildren(before: Set<number>): void {
    let started = () => childPids().filter((pid) => !before.has(pid));
    for (let signal of ['SIGINT', 'SIGKILL'] as const) {
        let left = started();
        if (left.length === 0) return;
        for (let pid of left) {
            try {
                process.kill(pid, signal);
            } catch {
                // Ended meanwhile.
            }
        }
        for (let tick = 0; tick < CHILD_GRACE_TICKS && started().length > 0; tick++) system.sleep(1);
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
    /** Lines typed (or piped) while an input runs, handled after it. */
    let pending: string[] = [];
    /** The input ended (Ctrl+D, end of a pipe) while an input ran: exit once it and the pending lines are done. */
    let exitAfterRun = false;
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
        if (exitAfterRun) return;
        rl.setPrompt(buffer === '' ? '> ' : '... ');
        rl.prompt();
    };

    /** Run an input in a thread of its own, so that Ctrl+C can stop it; a promise result is waited for. */
    let evaluate = (code: string): Outcome => {
        let outcome: Outcome = { interrupted: true };
        let requested = false;
        let stop!: () => void;
        let stopped = new Promise<void>((done) => { stop = done; });
        let children = new Set(childPids());
        interrupt = () => {
            requested = true;
            stop();
        };
        try {
            parallel.waitForAny(() => {
                try {
                    let value = repl.run(code);
                    outcome = { value: isThenable(value) ? asyncMod.unwrap(value) : value };
                } catch (error) {
                    outcome = { error };
                }
            }, () => {
                asyncMod.unwrap(stopped);
                endChildren(children);
            });
        } finally {
            interrupt = undefined;
            // A stopped input never adopted the globals it created.
            repl.settle();
        }
        return requested ? { interrupted: true } : outcome;
    };

    /**
     * GraalJS: run an input; a promise result is waited for without blocking (the process cannot wait in a nested event
     * loop), and Ctrl+C stops the waiting and ends the programs the input started. An input that blocks (a synchronous
     * `system.sleep`) blocks the process, so Ctrl+C reaches it only afterwards. `done` gets the outcome.
     */
    let evaluateLater = (code: string, done: (outcome: Outcome) => void) => {
        let children = new Set(childPids());
        let value: unknown;
        try {
            value = repl.run(code);
        } catch (error) {
            done({ error });
            return;
        }
        if (!isThenable(value)) {
            done({ value });
            return;
        }
        let finished = false;
        let finish = (outcome: Outcome) => {
            if (finished) return;
            finished = true;
            interrupt = undefined;
            done(outcome);
        };
        interrupt = () => {
            endChildren(children);
            finish({ interrupted: true });
        };
        value.then((result: unknown) => finish({ value: result }), (error: unknown) => finish({ error }));
    };

    /** Run an input and show its outcome, then `next()`. */
    let runInput = (code: string, next: () => void) => {
        session.push(code);
        if (GRAAL) {
            evaluateLater(code, (outcome) => {
                report(outcome);
                next();
                drain();
            });
            return;
        }
        report(evaluate(code));
        next();
    };

    let report = (outcome: Outcome) => {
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
        let match = /^(\S+)\s*(.*)$/.exec(line)!;
        let name = match[1]!;
        let file = match[2]!;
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
                runInput(code.replace(/\n+$/, ''), prompt);
                return;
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

    let handleLine = (line: string) => {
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
        runInput(code, prompt);
    };

    /** Handle the lines typed while an input ran (GraalJS: once it is done). */
    let drain = () => {
        while (pending.length > 0 && interrupt === undefined) handleLine(pending.shift()!);
        if (exitAfterRun && interrupt === undefined) process.exit();
    };

    rl.on('line', (line: string) => {
        // The line listener runs again for a line typed while an input blocks: keep it for later (type-ahead).
        if (interrupt !== undefined) {
            pending.push(line);
            return;
        }
        handleLine(line);
        drain();
    });

    rl.on('SIGINT', () => {
        if (interrupt !== undefined) {
            pending = [];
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

    rl.on('close', () => {
        if (interrupt === undefined) process.exit();
        exitAfterRun = true;
    });

    console.log(`Welcome to the JavaScript REPL (${GRAAL ? 'GraalJS' : 'Rhino'}). Type ".help" for more information.`);
    prompt();
}
