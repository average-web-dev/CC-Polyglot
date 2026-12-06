// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// /rom/bin/bash.ts — interactive shell
//
// As a program: `bash` starts the interactive prompt on its TTY (the OS runs one per console); `bash -c "<line>"`
// runs one command line and exits with its status (child_process.exec uses it).
//
// Exports:
//   main(args)          — see above.
//   run(path, ...args)  — run a program in the foreground (child_process.spawnSync on the shell's TTY).
//   start()             — start the interactive prompt (a readline interface on process.stdin/stdout) and return;
//                         the shell lives on in its listeners.
//   getCwd()            — current working directory (process.cwd()).
//   setCwd(p)           — set the working directory (process.chdir()).

import readline from 'readline';
import { Key } from '/rom/lib/tty';
import * as tty from '/rom/lib/internal/tty';
import { spawnSync } from '/rom/lib/child_process';
import { programNames, resolveProgram } from '/rom/lib/internal/path';

import system   from 'system';
import fs       from 'fs';
import env      from 'env';
import util     from 'util';
import config   from 'config';

const cfg = config.define('bash', {
    aliases: {
        type: 'object', values: 'string', description: 'Command aliases: the first word of a line is replaced.',
        default: { dir: 'ls', copy: 'cp', move: 'mv', delete: 'rm', rs: 'redstone' },
    },
    autocompleteHidden: {
        type: 'boolean', default: false, description: 'Offer names starting with a dot when completing.',
    },
});

// Names that may follow `$` / `${...}` during variable expansion.
const VAR_RE = /\$\{([A-Za-z_][A-Za-z0-9_]*)\}|\$([A-Za-z_][A-Za-z0-9_]*)/g;
// A leading `NAME=` assignment token.
const ASSIGN_RE = /^([A-Za-z_][A-Za-z0-9_]*)=(.*)$/;

let warnedAboutConfig = false;

/** A setting of /etc/bash.json; an unreadable file (not a regular file, …) must not break every line: defaults, once warned. */
function setting<K extends keyof typeof cfg.schema>(key: K): ConfigValue<(typeof cfg.schema)[K]> {
    try {
        return cfg.get(key);
    } catch (error: any) {
        if (!warnedAboutConfig) {
            warnedAboutConfig = true;
            console.error(`bash: /etc/bash.json: ${error?.message ?? error}; using the defaults`);
        }
        return cfg.schema[key].default as ConfigValue<(typeof cfg.schema)[K]>;
    }
}

/** Expand `$NAME` / `${NAME}` against the environment; unknown vars become "". */
function expandVars(text: string): string {
    return text.replace(VAR_RE, (_m, braced, bare) => env.get(braced ?? bare) ?? '');
}

// ── Path helpers ───────────────────────────────────────────────────────────────
function resolvePath(p: string): string {
    if (p.startsWith('/')) return p;
    let raw = process.cwd().replace(/\/$/, '') + '/' + p;
    let out: string[] = [];
    for (let seg of raw.split('/')) {
        if (seg === '' || seg === '.') continue;
        if (seg === '..') { out.pop(); } else { out.push(seg); }
    }
    return '/' + out.join('/');
}

// ── Public API ─────────────────────────────────────────────────────────────────

export function getCwd(): string  { return process.cwd(); }
export function setCwd(p: string) { process.chdir(p); }

const formatError = tty.formatError;

/** Exit code of the last program (0 unless it failed or called process.exit). */
let lastExitCode = 0;

/** Whether this is the interactive shell (job control: each command in a process group of its own). */
let interactive = false;

/** Jobs stopped with Ctrl+Z, oldest first (`fg` continues the last one). Job control proper is M7's (#59). */
const stoppedJobs: { job: tty.Job; command: string }[] = [];

/** `bash`: the interactive shell on this program's TTY; `bash -c "<line>"`: run one command line and exit. */
export function main(args: string[]): void {
    if (args[0] === '-c') {
        processLine(args.slice(1).join(' '), null);
        process.exitCode = lastExitCode;
        return;
    }
    interactive = true;
    start();
}

/**
 * Run a program in the foreground, with the shell's streams. Bare names ('ls') are looked up on PATH, paths ('/',
 * './', '../') against the working directory. Programs are loaded with `require.uncached`, so their top-level code
 * runs on every invocation and edits take effect immediately. The program runs as a job of its own (see
 * /rom/lib/internal/tty): its own thread, `process.argv` = ['bash', path, ...args], a working directory of its own (it
 * starts in the shell's), a fresh stdin. The interactive shell runs it in a process group of its own and makes it the
 * TTY's foreground (Ctrl+C sends it SIGINT, Ctrl+Z stops it and gives the TTY back); `bash -c` runs it in its own
 * group (child_process.spawnSync). It keeps running while it has ref'd pending work, as a Node process would (#46);
 * when it ends, everything it left behind is discarded. A program that fails is reported on its stderr. Returns false
 * only if the program itself was not found.
 */
export function run(path: string, ...args: string[]): boolean {
    if (!interactive) {
        let result = spawnSync(path, args, { stdio: 'inherit' });
        if (result.error !== undefined) return false;
        lastExitCode = result.status ?? 1;
        if (result.signal !== null) lastExitCode = 128 + system.Signal[result.signal as SignalName];
        return true;
    }
    let resolved: string;
    try {
        resolved = resolveProgram(path, process.cwd());
    } catch {
        return false;
    }
    let self = tty.current();
    let job = tty.createJob({ stdin: self.stdin, stdout: self.stdout, stderr: self.stderr },
        ['bash', '/' + resolved.replace(/^\/+/, '')].concat(args), process.cwd(), { group: true });
    finished(job, [path, ...args].join(' '), tty.runForeground(job, resolved, args));
    return true;
}

/** A foreground job ended or stopped: remember its status, and a stopped job for `fg`. */
function finished(job: tty.Job, command: string, result: tty.ForegroundResult): void {
    lastExitCode = result.code;
    if (!result.stopped) return;
    stoppedJobs.push({ job, command });
    if (tty.cursorColumn() > 0) process.stdout.write('\n');
    console.log(`[${stoppedJobs.length}]+  Stopped                 ${command}`);
}

/** How long a stopped job that survived SIGHUP may run on after the shell closed, before it is killed. */
const HANGUP_GRACE_MS = 1000;

/**
 * The shell closes (`exit`, Ctrl+D): its stopped jobs get SIGHUP and then SIGCONT, as Linux does for orphaned stopped
 * process groups (a SIGHUP listener of a stopped job only runs once it continues). A job still running after a short
 * grace is killed, as the shell's jobs belong to it and its console must come back.
 */
function hangUpStoppedJobs(): void {
    let jobs = stoppedJobs.splice(0).map((entry) => entry.job);
    if (jobs.length === 0) return;
    for (let job of jobs) {
        tty.killGroup(job.pgid, 'SIGHUP');
        tty.killGroup(job.pgid, 'SIGCONT');
    }
    setTimeout(() => {
        for (let job of jobs) if (job.result === undefined) tty.killGroup(job.pgid, 'SIGKILL');
    }, HANGUP_GRACE_MS);
}

/** `fg [n]`: continue a stopped job (the last one, or number n) in the foreground. */
function foregroundJob(args: string[]): void {
    let index = args[0] === undefined ? stoppedJobs.length - 1 : Number(args[0].replace(/^%/, '')) - 1;
    let entry = stoppedJobs[index];
    if (entry === undefined) {
        console.error(`bash: fg: ${args[0] ?? 'current'}: no such job`);
        lastExitCode = 1;
        return;
    }
    stoppedJobs.splice(index, 1);
    console.log(entry.command);
    finished(entry.job, entry.command, tty.continueForeground(entry.job));
}

// ── Tab completion ───────────────────────────────────────────────────────────

const BUILTINS = ['cd', 'exit', 'export', 'unset', 'env', 'fg'];

/** Command names: the builtins and the programs on PATH. */
function completeCommand(prefix: string): string[] {
    let names: Record<string, true> = {};
    for (let b of BUILTINS) names[b] = true;
    for (let name of programNames()) names[name] = true;
    let out: string[] = [];
    for (let name of Object.keys(names)) if (name.startsWith(prefix)) out.push(name);
    return out.sort();
}

/**
 * readline completer: complete the command (first word) or a path argument. Candidates are names within the
 * directory being completed (directories with a trailing '/'); a single command or file match gets a trailing space.
 */
function completer(line: string): [string[], string] {
    let wordStart = line.lastIndexOf(' ') + 1;
    let word = line.slice(wordStart);
    let atCommand = line.slice(0, wordStart).trim() === '';

    if (atCommand && !word.includes('/')) {
        let names = completeCommand(word);
        return [names.length === 1 ? [names[0] + ' '] : names, word];
    }

    let slash = word.lastIndexOf('/');
    let dirPart = slash >= 0 ? word.slice(0, slash + 1) : '';
    let basePart = slash >= 0 ? word.slice(slash + 1) : word;
    let entries: FsDirent[];
    try { entries = fs.readdirSync(resolvePath(dirPart === '' ? '.' : dirPart), { withFileTypes: true }); }
    catch { return [[], basePart]; }
    let names: string[] = [];
    let onlyFile = false;
    let showHidden = setting('autocompleteHidden');
    for (let entry of entries) {
        if (!entry.name.startsWith(basePart)) continue;
        if (entry.name.startsWith('.') && !basePart.startsWith('.') && !showHidden) continue;
        let isDir = entry.isDirectory();
        names.push(isDir ? entry.name + '/' : entry.name);
        onlyFile = !isDir;
    }
    names.sort();
    if (names.length === 1 && onlyFile) names[0] += ' ';
    return [names, basePart];
}

// ── REPL ───────────────────────────────────────────────────────────────────────

/** The prompt: cwd in lime, `$` in light grey (ANSI styles; ignored on monochrome terminals). */
function makePrompt(): string {
    return util.styleText('greenBright', process.cwd()) + ' ' + util.styleText('white', '$') + ' ';
}

/**
 * Start the interactive shell: a readline interface on process.stdin/stdout with history, line editing and tab
 * completion. Returns immediately; the shell is driven by the interface's listeners. Ctrl+C clears the line, Ctrl+D
 * on an empty line or `exit` closes the shell.
 */
export function start(): void {
    let rl = readline.createInterface({
        input: process.stdin,
        output: process.stdout,
        completer,
        historySize: 100,
        prompt: makePrompt(),
    });

    function prompt(): void {
        // Start the prompt on a fresh row if a program left the cursor mid-line.
        if (tty.cursorColumn() > 0) process.stdout.write('\n');
        rl.setPrompt(makePrompt());
        rl.prompt();
    }

    rl.on('line', (input: string) => {
        try {
            processLine(input.trim(), rl);
        } catch (e) {
            console.error(formatError('/rom/bin/bash.js', e));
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
    // does; Ctrl+C and Ctrl+Z reach the programs it runs in the foreground instead.
    process.on('SIGINT', () => { if (!rl.closed) interrupt(); });
    process.on('SIGTSTP', () => { /* ignored */ });
    process.on('SIGQUIT', () => { /* ignored */ });

    // A promise rejected without a handler fails the program that created it (and is printed like any program error,
    // see run()). Rejections nobody owns anymore — the program already returned, or shell-level code — arrive here.
    let onRejection = (error: Error) => console.error(formatError('<promise>', error));
    system.on('unhandled_rejection', onRejection);
    rl.on('close', () => {
        system.off('unhandled_rejection', onRejection);
        hangUpStoppedJobs();
    });

    prompt();
}

function processLine(line: string, rl: Interface | null): void {
    // Expand $VAR / ${VAR} first, then split into words. Programs receive these
    // words verbatim — each program resolves its own paths against cwd.
    let parts: string[] = expandVars(line).match(/\S+/g) ?? [];
    if (parts.length === 0) return;
    // As in real bash, aliases only exist in the interactive shell (not `bash -c`, so not for exec either).
    let aliases = rl === null ? {} : setting('aliases');
    if (Object.prototype.hasOwnProperty.call(aliases, parts[0]!)) {
        let expansion: string[] = aliases[parts[0]!]!.match(/\S+/g) ?? [];
        parts = [...expansion, ...parts.slice(1)];
        if (parts.length === 0) return;
    }
    let cmd = parts[0] as string;
    let args = parts.slice(1);

    // ── Variable assignment (`NAME=value`) ───────────────────────────────
    let assign = ASSIGN_RE.exec(cmd);
    if (assign) {
        env.set(assign[1] as string, assign[2] as string);
        return;
    }

    // ── Built-ins ────────────────────────────────────────────────────────
    if (cmd === 'cd') {
        let raw = args[0];
        try {
            process.chdir(raw ? resolvePath(raw) : '/');
        } catch (e: any) {
            console.error(e?.code === 'ENOTDIR'
                ? `bash: cd: not a directory: ${raw ?? '/'}`
                : `bash: cd: no such file or directory: ${raw ?? '/'}`);
        }
        return;
    }

    if (cmd === 'exit') {
        if (rl !== null) {
            // Its 'close' hangs up the stopped jobs (Ctrl+D on an empty line closes it too).
            rl.close();
            process.stdout.write(tty.CSI.hideCursor);
        }
        return;
    }

    if (cmd === 'fg' && interactive) {
        foregroundJob(args);
        return;
    }

    if (cmd === 'export') {
        for (let a of args) {
            let m = ASSIGN_RE.exec(a);
            if (m) env.set(m[1] as string, m[2] as string);
            else if (!env.has(a)) env.set(a, '');   // `export NAME` declares an empty var
        }
        return;
    }

    if (cmd === 'unset') {
        for (let a of args) env.unset(a);
        return;
    }

    if (cmd === 'env') {
        let all = env.all();
        for (let name of Object.keys(all).sort()) console.log(`${name}=${all[name]}`);
        return;
    }

    // ── External program ─────────────────────────────────────────────────
    // Pause our interface while the program runs: the program owns the terminal (and gets a fresh stdin, see run()),
    // and we must not react to the same keys. Interactive programs block in main() or keep reading stdin; only when
    // the job has ended does the prompt come back.
    if (rl !== null) rl.pause();
    let found = run(cmd, ...args);
    if (!found) {
        console.error((cmd as string).includes('/')
            ? `bash: ${cmd}: No such file or directory`
            : `bash: ${cmd}: command not found`);
    }
}

/** Exit code of the last program run with run(). */
export function getExitCode(): number { return lastExitCode; }

