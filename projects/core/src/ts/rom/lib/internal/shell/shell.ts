// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/shell/shell.ts — what bash runs a command line with: lists (`;`, `&`), `&&` / `||`, pipelines
// over native pipes, redirects to files, builtins, and job control (#59).
//
// A pipeline's programs are jobs (internal/tty) of one process group; the interactive shell makes it the foreground
// of its TTY (Ctrl+C / Ctrl+Z reach all of it) and waits until all of it ended or stopped. `cmd &` starts it in the
// background instead (it neither gets the TTY's input nor its modes). Background lists of several pipelines, and
// builtins in the background, run in a subshell (`bash -c`). Builtins in a pipeline run in the shell itself, after
// the programs have started. A program whose reader went away gets SIGPIPE at its next write.

import fs from 'fs';
import env from 'env';
import type { PersistentHistory } from '/rom/lib/internal/history';
import system from 'system';
import * as tty from '/rom/lib/internal/tty';
import { createPipe, fileInput, FileWriteStream, PipeReadStream, PipeWriteStream } from '/rom/lib/internal/stream';
import { resolveProgram } from '/rom/lib/internal/path';
import { commandLines, parse, plainText, SyntaxError, type AndOr, type ListItem, type Pipeline, type Redirect, type SimpleCommand, type Word } from '/rom/lib/internal/shell/syntax';
import { expandAssignment, expandWord } from '/rom/lib/internal/shell/expand';
import { builtins, type Io } from '/rom/lib/internal/shell/builtins';
import { BASH, ExitCode, signalExitCode } from '/rom/lib/internal/constants';

const owner = { owner: () => tty.current().id };

/** A job of the shell's job table: one pipeline (or subshell) run in the background or stopped. */
export interface ShellJob {
    /** `%n`. */
    number: number;
    jobs: tty.Job[];
    text: string;
    /** What was last reported of it. */
    reported: 'running' | 'stopped' | 'done';
}

/** A redirected stream the shell opened (closed once the command ended). */
type Opened = PipeWriteStream | FileWriteStream;

/** A command of a pipeline, ready to run. */
type Stage =
    | { kind: 'job'; job: tty.Job; resolved: string; opened: Opened[] }
    | { kind: 'builtin'; name: string; args: string[]; io: Io; opened: Opened[]; input: PipeReadStream | null }
    | { kind: 'failed'; status: number; opened: Opened[]; input: PipeReadStream | null };

export interface ShellOptions {
    interactive: boolean;
    /** $0 (default: bash). */
    name?: string;
    /** $1, $2, … */
    positional?: string[];
    /** Aliases to apply (interactive shells: bash.aliases). */
    aliases?: () => Record<string, string>;
}

export class Shell {
    readonly interactive: boolean;
    /** $0: the script's name, or bash. */
    name: string;
    positional: string[];
    lastStatus = 0;
    lastBackground: number | undefined = undefined;
    /** The job table, oldest first; `current` is the most recent one stopped or put in the background. */
    readonly table: ShellJob[] = [];
    #order: ShellJob[] = [];
    /** Set by `exit`: the interactive shell closes once the line is done. */
    exitRequested = false;
    /** Interrupts a blocking builtin (`wait`) on Ctrl+C. */
    interruptWait: (() => void) | null = null;
    /** The interactive shell's history (its readline's, kept in $HISTFILE); null in a script. */
    history: PersistentHistory | null = null;
    #aliases: () => Record<string, string>;
    #depth = 0;

    constructor(options: ShellOptions) {
        this.interactive = options.interactive;
        this.name = options.name ?? 'bash';
        this.positional = options.positional ?? [];
        this.#aliases = options.aliases ?? (() => ({}));
    }

    /** The value of `$name`. */
    lookup(name: string): string | undefined {
        switch (name) {
            case '?': return String(this.lastStatus);
            case '$': return String(process.pid);
            case '!': return this.lastBackground === undefined ? '' : String(this.lastBackground);
            case '#': return String(this.positional.length);
            case '@': case '*': return this.positional.join(' ');
            case '0': return this.name;
        }
        if (/^\d+$/.test(name)) return this.positional[Number(name) - 1];
        return process.env[name];
    }

    /** Expand a word into its fields (`"$@"`: one field per positional parameter). */
    expand(word: Word): string[] {
        return expandWord(word, (name) => this.lookup(name), process.cwd(), env.get('HOME') ?? '/', this.positional);
    }

    /** Expand the value of an assignment: no field splitting and no globs (`X=*.txt` keeps the pattern). */
    expandValue(word: Word): string {
        return expandAssignment(word, (name) => this.lookup(name), env.get('HOME') ?? '/');
    }

    /** Run a command line; returns its status ($?). A syntax error is reported (status 2). */
    run(line: string): number {
        let items: ListItem[];
        try {
            items = parse(line, this.#aliases());
        } catch (error: unknown) {
            if (!(error instanceof SyntaxError)) throw error;
            console.error(`bash: ${error.message}`);
            return this.lastStatus = 2;
        }
        for (let item of items) {
            if (this.exitRequested) break;
            this.lastStatus = item.background ? this.#background(item.command) : this.#andOr(item.command);
        }
        return this.lastStatus;
    }

    /** `source file`: run each line of a file in this shell. */
    source(path: string, args: string[]): number {
        if (this.#depth > 16) {
            console.error('bash: source: too many nested files');
            return 1;
        }
        let text = fs.readFileSync(path, 'utf8') as string;
        let saved = this.positional;
        if (args.length > 0) this.positional = args;
        this.#depth++;
        try {
            for (let line of commandLines(text)) {
                if (this.exitRequested) break;
                if (line.trim() !== '') this.run(line);
            }
        } finally {
            this.#depth--;
            this.positional = saved;
        }
        return this.lastStatus;
    }

    #andOr(command: AndOr): number {
        let status = this.#pipeline(command.first, false);
        for (let { op, pipeline } of command.rest) {
            if (this.exitRequested) break;
            this.lastStatus = status;
            if ((op === '&&') === (status === 0)) status = this.#pipeline(pipeline, false);
        }
        return status;
    }

    /** `cmd &`: one pipeline of programs directly, anything else in a subshell. */
    #background(command: AndOr): number {
        let simple = command.rest.length === 0
            && command.first.commands.every((c) => c.words.length > 0 && !this.#isBuiltin(c));
        if (simple) return this.#pipeline(command.first, true);
        let subshell: Pipeline = {
            text: command.text,
            commands: [{ assignments: [], redirects: [], text: command.text, words: [
                literal(SUBSHELL), literal(command.text), literal(this.name), ...this.positional.map(literal),
            ] }],
        };
        return this.#pipeline(subshell, true, command.text);
    }

    #isBuiltin(command: SimpleCommand): boolean {
        let first = command.words[0];
        let name = first === undefined ? undefined : plainText(first);
        return name !== undefined && Object.prototype.hasOwnProperty.call(builtins, name);
    }

    /** Run a pipeline; returns the status of its last command (128 + SIGTSTP if it was stopped). */
    #pipeline(pipeline: Pipeline, background: boolean, text = pipeline.text): number {
        let self = tty.current();
        let stages: Stage[] = [];
        let pgid: number | undefined;
        let previousOutput: PipeReadStream | null = null;
        let count = pipeline.commands.length;
        try {
            // Plain loops: a builtin may block, which it cannot inside an Array callback.
            for (let index = 0; index < count; index++) {
                let command = pipeline.commands[index]!;
                let input = previousOutput;
                previousOutput = null;
                let opened: Opened[] = [];
                let streams: tty.Stdio = { stdin: input ?? self.stdin, stdout: self.stdout, stderr: self.stderr };
                if (index < count - 1) {
                    let pipe = createPipe(owner, 1);
                    streams.stdout = pipe.writable;
                    opened.push(pipe.writable);
                    previousOutput = pipe.readable;
                }
                let words: string[];
                try {
                    words = [];
                    for (let word of command.words) words.push(...this.expand(word));
                    streams = this.#redirect(command.redirects, streams, opened);
                } catch (error: unknown) {
                    console.error(`bash: ${(error as Error).message}`);
                    stages.push({ kind: 'failed', status: 1, opened, input });
                    continue;
                }
                let assignments: Record<string, string> = {};
                for (let { name, value } of command.assignments) assignments[name] = this.expandValue(value);
                if (words.length === 0) {
                    // Only assignments (and redirects): they set the shell's variables.
                    if (count === 1) for (let name of Object.keys(assignments)) process.env[name] = assignments[name]!;
                    stages.push({ kind: 'failed', status: 0, opened, input });
                    continue;
                }
                let [name, ...args] = words as [string, ...string[]];
                if (Object.prototype.hasOwnProperty.call(builtins, name)) {
                    stages.push({ kind: 'builtin', name, args, io: ioOf(streams, count > 1), opened, input });
                    continue;
                }
                let resolved: string;
                try {
                    resolved = resolveProgram(name, process.cwd(), assignments.PATH);
                } catch {
                    streams.stderr.write(name.includes('/')
                        ? `bash: ${name}: No such file or directory\n` : `bash: ${name}: command not found\n`);
                    stages.push({ kind: 'failed', status: ExitCode.NOT_FOUND, opened, input });
                    continue;
                }
                // A subshell shows as `bash -c <line> $0 $1 …` (its main gets the words after `bash`, as a program's).
                let argv = name === SUBSHELL ? ['bash', BASH, '-c', ...args] : ['bash', '/' + resolved.replace(/^\/+/, ''), ...args];
                let job = tty.createJob(streams, argv, process.cwd(), {
                    env: Object.keys(assignments).length > 0 ? assignments : undefined,
                    ...(this.interactive ? pgid === undefined ? { group: true } : { pgid } : {}),
                    // Otherwise inherited: the programs of a background subshell stay in the background.
                    ...(background ? { background: true } : {}),
                });
                if (pgid === undefined) pgid = job.pgid;
                stages.push({ kind: 'job', job, resolved, opened });
            }
        } catch (error: unknown) {
            for (let stage of stages) {
                closeAll(stage.opened);
                if (stage.kind === 'job') tty.discardJob(stage.job);
            }
            throw error;
        }

        let jobs: tty.Job[] = [];
        for (let stage of stages) if (stage.kind === 'job') jobs.push(stage.job);
        let terminal = self.tty;
        if (!background && this.interactive && pgid !== undefined && terminal !== null) tty.setForeground(terminal, pgid);
        for (let [index, stage] of stages.entries()) {
            if (stage.kind !== 'job') continue;
            try {
                tty.start(stage.job, stage.resolved);
            } catch (error: unknown) {
                if ((error as { code?: unknown } | null)?.code === 'ENOEXEC') {
                    // No language runs it (a shebang naming none): this command fails, as in bash.
                    let { job, opened } = stage;
                    try {
                        job.stderr.write(`bash: ${job.argv[1]}: cannot execute: exec format error\n`);
                    } catch {
                        // Its stderr is gone: nothing to report to.
                    }
                    jobs.splice(jobs.indexOf(job), 1);
                    let input = job.stdin !== self.stdin && !(job.stdin.isTTY) ? job.stdin : null;
                    stages[index] = { kind: 'failed', status: ExitCode.CANNOT_EXECUTE, opened, input };
                    continue;
                }
                for (let rest of stages.slice(index)) {
                    closeAll(rest.opened);
                    if (rest.kind === 'job') tty.discardJob(rest.job);
                }
                throw error;
            }
            let { job, opened } = stage;
            for (let output of opened) {
                if (output instanceof PipeWriteStream) output.onBrokenPipe = () => tty.kill(job, 'SIGPIPE');
            }
            // Once it ended: close the pipes and files it wrote to, and its input pipe (its writer gets SIGPIPE).
            let input = job.stdin !== self.stdin && !(job.stdin.isTTY) ? job.stdin : null;
            whenEnded(job, () => {
                closeAll(opened);
                if (input !== null) input.destroy();
            });
        }

        let status = 0;
        for (let index = 0; index < stages.length; index++) {
            let stage = stages[index]!;
            // Builtins do not read their input: once they are done (or the command failed), the pipe's writer gets
            // SIGPIPE instead of blocking when the pipe is full.
            if (stage.kind === 'failed') {
                closeAll(stage.opened);
                stage.input?.destroy();
                if (index === count - 1) status = stage.status;
            } else if (stage.kind === 'builtin') {
                let result: number;
                try {
                    result = this.#runBuiltin(stage.name, stage.args, stage.io, count > 1);
                } finally {
                    closeAll(stage.opened);
                    stage.input?.destroy();
                }
                if (index === count - 1) status = result;
            }
        }

        if (jobs.length === 0) return status;
        let last = stages[count - 1]!;
        if (background) {
            let entry = this.#addJob(jobs, text);
            this.lastBackground = jobs[jobs.length - 1]!.id;
            if (this.interactive) console.error(`[${entry.number}] ${this.lastBackground}`);
            return 0;
        }
        let result: tty.ForegroundResult;
        if (this.interactive && terminal !== null) {
            result = tty.waitForeground(jobs);
        } else {
            tty.waitAll(jobs);
            result = jobs[jobs.length - 1]!.result!;
        }
        if (result.stopped) {
            let entry = this.#addJob(jobs, text);
            entry.reported = 'stopped';
            this.#report(entry, 'Stopped');
            return result.code;
        }
        return last.kind === 'job' ? statusOf(last.job.result!) : status;
    }

    /** Apply redirects to `streams` (in order: `> f 2>&1` sends both to f). Opened files go to `opened`. */
    #redirect(redirects: Redirect[], streams: tty.Stdio, opened: Opened[]): tty.Stdio {
        let result = { ...streams };
        for (let redirect of redirects) {
            let fields = this.expand(redirect.target);
            if (fields.length !== 1) throw new Error(`${redirect.target.raw}: ambiguous redirect`);
            let target = fields[0]!;
            if (redirect.op === '>&' || redirect.op === '<&') {
                if (redirect.op === '<&') continue;
                let from = target === '2' ? result.stderr : target === '1' ? result.stdout : undefined;
                if (from === undefined) throw new Error(`${target}: bad file descriptor`);
                if (redirect.fd === 2 || redirect.fd === -1) result.stderr = from;
                if (redirect.fd === 1 || redirect.fd === -1) result.stdout = from;
                continue;
            }
            let path = absolute(target);
            if (redirect.op === '<') {
                if (redirect.fd !== 0) throw new Error(`${redirect.fd}: bad file descriptor`);
                try {
                    result.stdin = fileInput(path, owner);
                } catch (error: any) {
                    throw new Error(`${target}: ${fileError(error)}`);
                }
                continue;
            }
            if (redirect.fd !== 1 && redirect.fd !== 2 && redirect.fd !== -1) {
                throw new Error(`${redirect.fd}: bad file descriptor`);
            }
            let file: FileWriteStream;
            try {
                if (fs.existsSync(path) && fs.statSync(path).isDirectory()) throw Object.assign(new Error(), { code: 'EISDIR' });
                file = new FileWriteStream(path, { flags: redirect.op === '>>' ? 'a' : 'w' }, redirect.fd === 2 ? 2 : 1);
            } catch (error: any) {
                throw new Error(`${target}: ${fileError(error)}`);
            }
            opened.push(file);
            if (redirect.fd === 1 || redirect.fd === -1) result.stdout = file;
            if (redirect.fd === 2 || redirect.fd === -1) result.stderr = file;
        }
        return result;
    }

    #runBuiltin(name: string, args: string[], io: Io, inPipeline: boolean): number {
        let builtin = builtins[name]!;
        if (builtin.raw !== undefined) return builtin.raw(args, io, this);
        let outcome = builtin.command.tryParse(args, name);
        if (!outcome.ok) {
            if ('help' in outcome) {
                io.out(outcome.help + '\n');
                return 0;
            }
            io.err(`bash: ${outcome.command}: ${outcome.error.message}\n${outcome.error.usage}\n`);
            return ExitCode.USAGE;
        }
        try {
            return builtin.run(outcome.args as never, io, this, inPipeline);
        } catch (error: unknown) {
            if (tty.exitCodeOf(error) !== undefined) throw error;
            io.err(`bash: ${name}: ${(error as Error)?.message ?? error}\n`);
            return 1;
        }
    }

    // ── Job control ──────────────────────────────────────────────────────────────

    #addJob(jobs: tty.Job[], text: string): ShellJob {
        let number = this.table.reduce((max, entry) => Math.max(max, entry.number), 0) + 1;
        let entry: ShellJob = { number, jobs, text, reported: 'running' };
        this.table.push(entry);
        this.#makeCurrent(entry);
        return entry;
    }

    #makeCurrent(entry: ShellJob): void {
        this.#order = [entry, ...this.#order.filter((other) => other !== entry)];
    }

    /** `+` for the current job, `-` for the previous one. */
    marker(entry: ShellJob): string {
        return this.#order[0] === entry ? '+' : this.#order[1] === entry ? '-' : ' ';
    }

    /** What a job is doing now. */
    stateOf(entry: ShellJob): 'running' | 'stopped' | 'done' {
        let live = entry.jobs.filter((job) => job.result === undefined);
        if (live.length === 0) return 'done';
        return live.every((job) => job.stopped) ? 'stopped' : 'running';
    }

    /** `Done`, `Exit 2`, `Terminated`, `Stopped`, `Running`. */
    describe(entry: ShellJob): string {
        let state = this.stateOf(entry);
        if (state === 'running') return 'Running';
        if (state === 'stopped') return 'Stopped';
        let result = entry.jobs[entry.jobs.length - 1]!.result!;
        if (result.signal !== undefined && result.signal !== 'SIGPIPE') return (result.error as Error)?.message ?? result.signal;
        return result.code === 0 ? 'Done' : `Exit ${result.code}`;
    }

    #report(entry: ShellJob, state: string): void {
        if (tty.cursorColumn() > 0) process.stdout.write('\n');
        let suffix = state === 'Running' ? ' &' : '';
        console.log(`[${entry.number}]${this.marker(entry)}  ${state.padEnd(24)}${entry.text}${suffix}`);
    }

    /** Before a prompt: report jobs that ended or stopped since; forget the ended ones. */
    notify(): void {
        for (let entry of this.table.slice()) {
            let state = this.stateOf(entry);
            if (state === entry.reported) continue;
            if (state !== 'running') this.#report(entry, this.describe(entry));
            entry.reported = state;
            if (state === 'stopped') this.#makeCurrent(entry);
            if (state === 'done') this.#forget(entry);
        }
    }

    #forget(entry: ShellJob): void {
        let index = this.table.indexOf(entry);
        if (index >= 0) this.table.splice(index, 1);
        this.#order = this.#order.filter((other) => other !== entry);
    }

    /** The job `spec` names: `%n`, `%+` / `%%` / none (the current one), `%-`, `%prefix`, or a pid. */
    find(spec: string | undefined): ShellJob | undefined {
        let live = (entry: ShellJob) => this.table.includes(entry);
        if (spec === undefined || spec === '%' || spec === '%%' || spec === '%+') return this.#order.find(live);
        if (spec === '%-') return this.#order.filter(live)[1];
        if (/^%\d+$/.test(spec)) return this.table.find((entry) => entry.number === Number(spec.slice(1)));
        if (spec.startsWith('%')) return this.table.find((entry) => entry.text.startsWith(spec.slice(1)));
        if (/^\d+$/.test(spec)) return this.table.find((entry) => entry.jobs.some((job) => job.id === Number(spec)));
        return undefined;
    }

    /** `fg`: continue a job in the foreground and wait for it. */
    foreground(entry: ShellJob): number {
        console.log(entry.text);
        let result = tty.continueForeground(entry.jobs);
        if (result.stopped) {
            entry.reported = 'stopped';
            this.#makeCurrent(entry);
            this.#report(entry, 'Stopped');
            return result.code;
        }
        this.#forget(entry);
        return statusOf(entry.jobs[entry.jobs.length - 1]!.result!);
    }

    /** `bg`: continue a stopped job in the background. */
    background(entry: ShellJob): void {
        tty.continueBackground(entry.jobs);
        entry.reported = 'running';
        this.#makeCurrent(entry);
        console.log(`[${entry.number}]${this.marker(entry)} ${entry.text} &`);
    }

    /**
     * `wait`: block until the jobs ended (Ctrl+C stops waiting: status 130). Returns the last one's status. A stopped
     * job is not waited for (it would never end): the status is 148 (128 + SIGTSTP), as in bash.
     */
    wait(entries: ShellJob[]): number {
        // Ctrl+C must reach the shell as SIGINT: the prompt's raw mode is off while it waits.
        let terminal = this.interactive ? tty.current().tty : null;
        let raw = terminal !== null && terminal.isRaw;
        if (raw) terminal!.setRawMode(false);
        try {
            return this.#wait(entries);
        } finally {
            if (raw) terminal!.setRawMode(true);
        }
    }

    #wait(entries: ShellJob[]): number {
        let interrupted = false;
        let status = 0;
        for (let entry of entries) {
            if (this.stateOf(entry) === 'stopped') {
                status = signalExitCode(system.Signal.SIGTSTP);
                continue;
            }
            while (!interrupted && this.stateOf(entry) === 'running') {
                // Ctrl+C (the shell's SIGINT listener, which runs while the shell waits) ends the wait.
                this.interruptWait = () => { interrupted = true; };
                tty.waitOnce();
                this.interruptWait = null;
            }
            if (interrupted) return signalExitCode(system.Signal.SIGINT);
            if (this.stateOf(entry) === 'stopped') {
                status = signalExitCode(system.Signal.SIGTSTP);
                continue;
            }
            status = statusOf(entry.jobs[entry.jobs.length - 1]!.result!);
            this.#forget(entry);
        }
        return status;
    }

    /**
     * The shell closes (`exit`, Ctrl+D): its jobs get SIGHUP and the stopped ones SIGCONT, as Linux does for
     * orphaned process groups; whatever still runs after a short grace is killed (the console must come back).
     */
    hangUp(): void {
        let groups = this.table.splice(0).map((entry) => entry.jobs);
        this.#order = [];
        if (groups.length === 0) return;
        for (let jobs of groups) {
            // No prompt follows: the hung-up jobs report their own end.
            for (let job of jobs) job.heldByShell = false;
            tty.killGroup(jobs[0]!.pgid, 'SIGHUP');
            tty.killGroup(jobs[0]!.pgid, 'SIGCONT');
        }
        setTimeout(() => {
            for (let jobs of groups) for (let job of jobs) if (job.result === undefined) tty.kill(job, 'SIGKILL');
        }, HANGUP_GRACE_MS);
    }
}

/** How long a job that survived SIGHUP may run on after the shell closed, before it is killed. */
const HANGUP_GRACE_MS = 1000;

/** The program a background subshell runs (see #background). */
const SUBSHELL = '/rom/lib/internal/shell/subshell';

/** A word that is just `text`. */
function literal(text: string): Word {
    return { parts: [{ kind: 'text', text, quoted: true }], raw: text };
}

/** $? of a finished program: its code (128 + n for signal n). */
function statusOf(result: tty.JobResult): number {
    return result.code;
}

function absolute(path: string): string {
    if (path.startsWith('/')) return path;
    let out: string[] = [];
    for (let segment of (process.cwd() + '/' + path).split('/')) {
        if (segment === '' || segment === '.') continue;
        if (segment === '..') out.pop(); else out.push(segment);
    }
    return '/' + out.join('/');
}

function fileError(error: any): string {
    switch (error?.code) {
        case 'ENOENT': return 'No such file or directory';
        case 'EISDIR': return 'Is a directory';
        case 'EACCES': case 'EROFS': return 'Permission denied';
        case 'ENOTDIR': return 'Not a directory';
        default: return String(error?.message ?? error);
    }
}

function closeAll(opened: Opened[]): void {
    for (let stream of opened) if (stream.writable) stream.end();
}

/** Call `fn` (in a thread of the calling program) once `job` has ended. */
function whenEnded(job: tty.Job, fn: () => void): void {
    let check = () => {
        if (job.result !== undefined) fn();
        else job.watchers.push(check);
    };
    check();
}

/** The io of a builtin: its streams, written to as text. */
function ioOf(streams: tty.Stdio, inPipeline: boolean): Io {
    return {
        stdout: streams.stdout,
        stderr: streams.stderr,
        inPipeline,
        out: (text: string) => { streams.stdout.write(text); },
        err: (text: string) => { streams.stderr.write(text); },
    };
}

