// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/shell/builtins.ts — bash's builtin commands. Each has a util.defineCommand definition (its
// `--help`, Tab completion and `help <name>`); they write to the io they are given (redirects, pipes).

import env from 'env';
import fs from 'fs';
import { defineCommand } from 'util';
import { spawnSync } from 'child_process';
import { command as killProgram } from '/rom/os/bin/kill';
import { bashConfig, setting } from '/rom/lib/internal/shell/settings';
import { findProgram } from '/rom/lib/internal/path';
import { quote } from '/rom/lib/internal/shell/syntax';
import type { Shell, ShellJob } from '/rom/lib/internal/shell/shell';
import type { OutputStream } from '/rom/lib/internal/tty';
import { ExitCode } from '/rom/lib/internal/constants';
import { COMPLETE_ENV, COMPLETE_HIDDEN_ENV, COMPLETIONS_DIR, programName } from '/rom/lib/internal/shell/metadata';

/** Where a builtin writes. */
export interface Io {
    stdout: OutputStream;
    stderr: OutputStream;
    /** It runs in a pipeline (in bash a subshell: `cd` and `exit` change nothing). */
    inPipeline: boolean;
    out(text: string): void;
    err(text: string): void;
}

export interface Builtin {
    command: Command<any>;
    run(args: unknown, io: Io, shell: Shell, inPipeline: boolean): number;
    /** Takes the words as they are (`command` is only its help and completion). */
    raw?(words: string[], io: Io, shell: Shell): number;
}

function builtin<D>(command: Command<D>, run: (args: Args<D>, io: Io, shell: Shell, inPipeline: boolean) => number): Builtin {
    return { command, run: run as Builtin['run'] };
}

function resolvePath(path: string): string {
    if (path.startsWith('/')) return path;
    let out: string[] = [];
    for (let segment of (process.cwd() + '/' + path).split('/')) {
        if (segment === '' || segment === '.') continue;
        if (segment === '..') out.pop(); else out.push(segment);
    }
    return '/' + out.join('/');
}

/** Job specs (`%1`, `%+`, …) of the running shell, for completion. */
let currentShell: Shell | undefined;
export function setCompletionShell(shell: Shell): void {
    currentShell = shell;
}

function completeJobs(partial: string): string[] {
    return (currentShell?.table ?? []).map((entry) => `%${entry.number}`).filter((spec) => spec.startsWith(partial));
}

function jobOrFail(shell: Shell, spec: string | undefined, name: string, io: Io): ShellJob | undefined {
    let entry = shell.find(spec);
    if (entry === undefined) io.err(`bash: ${name}: ${spec ?? 'current'}: no such job\n`);
    return entry;
}

const cd = defineCommand({
    name: 'cd',
    description: 'Change the working directory (default: /; `-`: the previous one).',
    positionals: [{ name: 'dir', complete: 'directory' }],
});

const pwd = defineCommand({ name: 'pwd', description: 'Print the working directory.' });

const exit = defineCommand({
    name: 'exit',
    description: 'Close the shell (with the status of the last command, or `status`).',
    positionals: [{ name: 'status', type: 'integer' }],
});

const exportCommand = defineCommand({
    name: 'export',
    description: 'Set environment variables (`NAME=value`), or declare them; without arguments, list them.',
    positionals: [{ name: 'assignment', variadic: true, complete: (partial) => Object.keys(env.all()).filter((name) => name.startsWith(partial)) }],
});

const unset = defineCommand({
    name: 'unset',
    description: 'Remove environment variables.',
    positionals: [{ name: 'name', variadic: true, complete: (partial) => Object.keys(env.all()).filter((name) => name.startsWith(partial)) }],
});

const completeAlias = (partial: string) => Object.keys(setting('aliases')).filter((name) => name.startsWith(partial));

const alias = defineCommand({
    name: 'alias',
    description: 'Define aliases (`name=value`, kept in bash.aliases) or print them; without arguments, list all.',
    positionals: [{ name: 'definition', variadic: true, complete: completeAlias }],
    examples: ['alias ll="ls -l"'],
});

const unalias = defineCommand({
    name: 'unalias',
    description: 'Remove aliases.',
    options: { all: { short: 'a', description: 'Remove every alias' } },
    positionals: [{ name: 'name', variadic: true, complete: completeAlias }],
});

const history = defineCommand({
    name: 'history',
    description: 'Print the command history (the last `count` lines). The history is kept in $HISTFILE '
        + '(default ~/.bash_history): every command is added to it at once.',
    options: {
        clear: { short: 'c', description: 'Clear the history (with -w also the file)' },
        read: { short: 'r', description: 'Add the lines of the history file (e.g. those of other shells)' },
        write: { short: 'w', description: 'Replace the history file with this shell\'s history' },
    },
    positionals: [{ name: 'count', type: 'integer' }],
});

const source = defineCommand({
    name: 'source',
    description: 'Run the commands of a file in this shell (also `.`).',
    positionals: [{ name: 'file', required: true, complete: 'file' }, { name: 'args', variadic: true, passthrough: true }],
});

const type = defineCommand({
    name: 'type',
    description: 'Say what each name is: an alias, a builtin or a program (and where).',
    positionals: [{ name: 'name', required: true, variadic: true, complete: 'program' }],
});

const help = defineCommand({
    name: 'help',
    description: 'Without a name: list the builtins and where to find more. With one: the help of a builtin, else its man page.',
    positionals: [{ name: 'name', complete: (partial) => Object.keys(builtins).filter((name) => name.startsWith(partial)) }],
});

const jobs = defineCommand({
    name: 'jobs',
    description: 'List the jobs: stopped or running in the background.',
    options: {
        long: { short: 'l', description: 'Show the process ids too' },
        pids: { short: 'p', description: 'Show only the process ids' },
    },
    positionals: [{ name: 'job', variadic: true, complete: completeJobs }],
});

const fg = defineCommand({
    name: 'fg',
    description: 'Continue a job in the foreground (default: the current one, `%+`).',
    positionals: [{ name: 'job', complete: completeJobs }],
});

const bg = defineCommand({
    name: 'bg',
    description: 'Continue stopped jobs in the background (default: the current one).',
    positionals: [{ name: 'job', variadic: true, complete: completeJobs }],
});

const wait = defineCommand({
    name: 'wait',
    description: 'Wait until jobs (default: all) have ended; the status is the last one\'s.',
    positionals: [{ name: 'job', variadic: true, complete: completeJobs }],
});

const complete = defineCommand({
    name: 'complete',
    description: 'Keep programs\' command lines for Tab completion: run each program once (with '
        + `${COMPLETE_ENV}=definition, which makes command.parse() print its definition) and write the definition to `
        + `${COMPLETIONS_DIR}/<name>.json, so that the shell completes it without running it. Without programs, list `
        + 'the kept ones.',
    options: { remove: { short: 'r', description: 'Remove the kept definitions' } },
    positionals: [{ name: 'program', variadic: true, complete: 'program' }],
    examples: ['complete mytool', 'complete -r mytool'],
});

/** Run `program` for its definition and keep it in the completions directory. */
function keepCompletion(program: string, io: Io): boolean {
    let path = program.includes('/') ? resolvePath(program) : findProgram(program);
    if (path === undefined) {
        io.err(`bash: complete: ${program}: not found\n`);
        return false;
    }
    let childEnv: Record<string, string> = {};
    for (let [name, value] of Object.entries(process.env)) if (value !== undefined) childEnv[name] = value;
    childEnv[COMPLETE_ENV] = 'definition';
    delete childEnv[COMPLETE_HIDDEN_ENV];
    let result = spawnSync(path, [], { stdio: 'pipe', env: childEnv });
    let entry: unknown;
    try {
        entry = result.status === 0 ? JSON.parse(result.stdout) : undefined;
    } catch {
        entry = undefined;
    }
    if (entry === null || typeof entry !== 'object' || typeof (entry as { definition?: unknown }).definition !== 'object') {
        io.err(`bash: complete: ${program}: no command definition (does it call command.parse()?)\n`);
        return false;
    }
    fs.mkdirSync(COMPLETIONS_DIR, { recursive: true });
    fs.writeFileSync(`${COMPLETIONS_DIR}/${programName(path)}.json`, JSON.stringify(entry) + '\n');
    return true;
}

const trueCommand = defineCommand({ name: 'true', description: 'Do nothing, successfully (status 0).' });
const falseCommand = defineCommand({ name: 'false', description: 'Do nothing, unsuccessfully (status 1).' });

function printAlias(io: Io, name: string, value: string): void {
    io.out(`alias ${name}='${value.replace(/'/g, `'\\''`)}'\n`);
}

/** The builtins by name. */
export const builtins: Record<string, Builtin> = {
    cd: builtin(cd, (args, io, _shell, inPipeline) => {
        let target: string | undefined = args.positionals.dir;
        let previous = target === '-';
        if (previous) target = env.get('OLDPWD') ?? process.cwd();
        let path = resolvePath(target ?? env.get('HOME') ?? '/');
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) {
            io.err(`bash: cd: ${target ?? path}: No such file or directory\n`);
            return 1;
        }
        if (!stat.isDirectory()) {
            io.err(`bash: cd: ${target ?? path}: Not a directory\n`);
            return 1;
        }
        if (previous) io.out(target + '\n');
        if (inPipeline) return 0;
        env.set('OLDPWD', process.cwd());
        process.chdir(path);
        return 0;
    }),
    pwd: builtin(pwd, (_args, io) => { io.out(process.cwd() + '\n'); return 0; }),
    exit: builtin(exit, (args, _io, shell, inPipeline) => {
        let status: number | undefined = args.positionals.status;
        if (!inPipeline) shell.exitRequested = true;
        return status === undefined ? shell.lastStatus : status & 255;
    }),
    export: builtin(exportCommand, (args, io) => {
        let list: string[] = args.positionals.assignment;
        if (list.length === 0) {
            for (let name of Object.keys(process.env).sort()) io.out(`export ${name}=${quote(process.env[name]!)}\n`);
            return 0;
        }
        let status = 0;
        for (let entry of list) {
            let match = /^([A-Za-z_][A-Za-z0-9_]*)(?:=([\s\S]*))?$/.exec(entry);
            if (match === null) {
                io.err(`bash: export: \`${entry}': not a valid identifier\n`);
                status = 1;
            } else if (match[2] !== undefined) {
                process.env[match[1]!] = match[2];
            } else if (process.env[match[1]!] === undefined) {
                env.set(match[1]!, '');
            }
        }
        return status;
    }),
    unset: builtin(unset, (args) => {
        for (let name of args.positionals.name as string[]) delete process.env[name];
        return 0;
    }),
    alias: builtin(alias, (args, io) => {
        let aliases = { ...setting('aliases') };
        let list: string[] = args.positionals.definition;
        if (list.length === 0) {
            for (let name of Object.keys(aliases).sort()) printAlias(io, name, aliases[name]!);
            return 0;
        }
        let status = 0;
        let changed = false;
        for (let entry of list) {
            let eq = entry.indexOf('=');
            if (eq < 0) {
                if (Object.prototype.hasOwnProperty.call(aliases, entry)) printAlias(io, entry, aliases[entry]!);
                else { io.err(`bash: alias: ${entry}: not found\n`); status = 1; }
                continue;
            }
            let name = entry.slice(0, eq);
            if (!/^[^\s/'"$=|&;<>()]+$/.test(name)) {
                io.err(`bash: alias: \`${name}': invalid alias name\n`);
                status = 1;
                continue;
            }
            aliases[name] = entry.slice(eq + 1);
            changed = true;
        }
        if (changed) bashConfig.set('aliases', aliases);
        return status;
    }),
    unalias: builtin(unalias, (args, io) => {
        let aliases = { ...setting('aliases') };
        if (args.get('all')) {
            bashConfig.set('aliases', {});
            return 0;
        }
        let names: string[] = args.positionals.name;
        if (names.length === 0) {
            io.err('bash: unalias: usage: unalias [-a] name...\n');
            return ExitCode.USAGE;
        }
        let status = 0;
        for (let name of names) {
            if (!Object.prototype.hasOwnProperty.call(aliases, name)) {
                io.err(`bash: unalias: ${name}: not found\n`);
                status = 1;
                continue;
            }
            delete aliases[name];
        }
        bashConfig.set('aliases', aliases);
        return status;
    }),
    history: builtin(history, (args, io, shell) => {
        let history = shell.history;
        if (history === null) return 0;
        if (args.get('clear') || args.get('read') || args.get('write')) {
            if (args.get('clear')) history.clear();
            if (args.get('read')) history.read();
            if (args.get('write')) history.write();
            return 0;
        }
        let lines = history.lines();
        let count: number | undefined = args.positionals.count;
        let start = count === undefined ? 0 : Math.max(0, lines.length - count);
        for (let i = start; i < lines.length; i++) io.out(`${String(i + 1).padStart(5)}  ${lines[i]}\n`);
        return 0;
    }),
    source: builtin(source, (args, io, shell) => {
        let file: string = args.positionals.file;
        let path = resolvePath(file);
        if (!fs.existsSync(path) || fs.statSync(path).isDirectory()) {
            io.err(`bash: source: ${file}: No such file or directory\n`);
            return 1;
        }
        return shell.source(path, args.positionals.args as string[]);
    }),
    type: builtin(type, (args, io) => {
        let status = 0;
        let aliases = setting('aliases');
        for (let name of args.positionals.name as string[]) {
            if (Object.prototype.hasOwnProperty.call(aliases, name)) {
                io.out(`${name} is aliased to \`${aliases[name]}'\n`);
            } else if (Object.prototype.hasOwnProperty.call(builtins, name)) {
                io.out(`${name} is a shell builtin\n`);
            } else {
                let found = name.includes('/') ? (fs.existsSync(resolvePath(name)) ? resolvePath(name) : undefined) : findProgram(name);
                if (found === undefined) {
                    io.err(`bash: type: ${name}: not found\n`);
                    status = 1;
                } else {
                    io.out(`${name} is ${found}\n`);
                }
            }
        }
        return status;
    }),
    help: builtin(help, (args, io, shell) => {
        let name: string | undefined = args.positionals.name;
        if (name === undefined) {
            io.out('bash: the shell of CC: Polyglot. Type `help <name>` for a builtin or a program, `man <name>` for a '
                + 'manual page, `programs` for the programs.\n\nBuiltins:\n');
            let names = Object.keys(builtins).sort();
            let width = Math.max(...names.map((n) => n.length)) + 2;
            for (let builtin of names) {
                io.out(`  ${builtin.padEnd(width)}${builtins[builtin]!.command.description ?? ''}\n`);
            }
            io.out('\nSyntax: a | b (pipe), a > f, a >> f, a < f, a 2> f, a 2>&1 (redirects), a; b, a && b, a || b, '
                + 'a & (background), \'…\' "…" \\ (quoting), * ? [..] (globs), $NAME, $?. See `man bash`.\n');
            return 0;
        }
        let builtin = builtins[name];
        if (builtin !== undefined) {
            io.out(builtin.command.help(name) + '\n');
            return 0;
        }
        // man with this builtin's streams (redirects, pipes), not as a command line of the shell.
        let result = spawnSync('/rom/os/bin/man', [name], { stdio: ['inherit', io.stdout, io.stderr] });
        return result.status ?? 1;
    }),
    jobs: builtin(jobs, (args, io, shell) => {
        let specs: string[] = args.positionals.job;
        let entries = specs.length === 0 ? shell.table.slice() : specs.map((spec) => shell.find(spec));
        let status = 0;
        for (let i = 0; i < entries.length; i++) {
            let entry = entries[i];
            if (entry === undefined) {
                io.err(`bash: jobs: ${specs[i]}: no such job\n`);
                status = 1;
                continue;
            }
            if (args.get('pids')) {
                io.out(entry.jobs.map((job) => job.id).join('\n') + '\n');
                continue;
            }
            let state = shell.describe(entry);
            let pids = args.get('long') ? `${entry.jobs[0]!.id} ` : '';
            io.out(`[${entry.number}]${shell.marker(entry)}  ${pids}${state.padEnd(24)}${entry.text}${state === 'Running' ? ' &' : ''}\n`);
        }
        return status;
    }),
    fg: builtin(fg, (args, io, shell, inPipeline) => {
        if (!shell.interactive || inPipeline) { io.err('bash: fg: no job control\n'); return 1; }
        let entry = jobOrFail(shell, args.positionals.job, 'fg', io);
        return entry === undefined ? 1 : shell.foreground(entry);
    }),
    bg: builtin(bg, (args, io, shell, inPipeline) => {
        if (!shell.interactive || inPipeline) { io.err('bash: bg: no job control\n'); return 1; }
        let specs: (string | undefined)[] = args.positionals.job;
        if (specs.length === 0) specs = [undefined];
        let status = 0;
        for (let spec of specs) {
            let entry = jobOrFail(shell, spec, 'bg', io);
            if (entry === undefined) { status = 1; continue; }
            if (shell.stateOf(entry) !== 'stopped') {
                io.err(`bash: bg: job ${entry.number} already in background\n`);
                continue;
            }
            shell.background(entry);
        }
        return status;
    }),
    wait: builtin(wait, (args, io, shell) => {
        let specs: string[] = args.positionals.job;
        let entries: ShellJob[] = [];
        for (let spec of specs) {
            let entry = shell.find(spec.startsWith('%') || /^\d+$/.test(spec) ? spec : `%${spec}`);
            if (entry === undefined) {
                io.err(`bash: wait: ${spec}: no such job\n`);
                return ExitCode.NOT_FOUND;
            }
            entries.push(entry);
        }
        if (specs.length === 0) entries = shell.table.slice();
        // A stopped job would never end: bash does not wait for it either.
        for (let entry of entries) {
            if (shell.stateOf(entry) === 'stopped') io.err(`bash: wait: job ${entry.number} is stopped\n`);
        }
        return shell.wait(entries);
    }),
    // The kill program, with job specs: %n becomes the job's process group, or, without job control (a script: its
    // jobs are in the shell's own group), the job's processes.
    kill: { command: killProgram, run: () => 0, raw: (words, io, shell) => {
        let args: string[] = [];
        let terminated = words.indexOf('--') >= 0;
        for (let word of words) {
            if (!word.startsWith('%')) {
                args.push(word);
                continue;
            }
            let entry = jobOrFail(shell, word, 'kill', io);
            if (entry === undefined) return 1;
            if (!shell.interactive) {
                for (let job of entry.jobs) if (job.result === undefined) args.push(String(job.id));
                continue;
            }
            if (!terminated) {
                args.push('--');
                terminated = true;
            }
            args.push(`-${entry.jobs[0]!.pgid}`);
        }
        let result = spawnSync('/rom/os/bin/kill', args, { stdio: 'pipe' });
        if (result.stdout !== '') io.out(result.stdout);
        if (result.stderr !== '') io.err(result.stderr);
        return result.status ?? 1;
    } },
    complete: builtin(complete, (args, io) => {
        let programs: string[] = args.positionals.program;
        if (programs.length === 0) {
            let names: string[] = [];
            try {
                names = (fs.readdirSync(COMPLETIONS_DIR) as string[]).filter((name) => name.endsWith('.json'));
            } catch {
                // No directory: nothing kept.
            }
            for (let name of names.sort()) io.out(`complete ${name.slice(0, -'.json'.length)}\n`);
            return 0;
        }
        let status = 0;
        for (let program of programs) {
            if (args.get('remove')) {
                let file = `${COMPLETIONS_DIR}/${programName(program)}.json`;
                if (fs.existsSync(file)) {
                    fs.rmSync(file);
                } else {
                    io.err(`bash: complete: ${program}: no completion kept\n`);
                    status = 1;
                }
            } else if (!keepCompletion(program, io)) {
                status = 1;
            }
        }
        return status;
    }),
    true: builtin(trueCommand, () => 0),
    false: builtin(falseCommand, () => 1),
};

builtins['.'] = builtins.source!;
