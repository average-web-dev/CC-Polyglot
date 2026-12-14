// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/util/command.ts — util.defineCommand (#79): one definition of a program's command line drives
// parsing, validation, `--help`, Tab completion in bash and the man page.
//
//   export const command = defineCommand({
//       description: 'List the files in a directory.',
//       options: { all: { type: 'boolean', short: 'a', description: 'Show hidden files' } },
//       positionals: [{ name: 'path', description: 'The directory', complete: 'directory' }],
//   });
//   export function main(argv: string[]) {
//       const args = command.parse(argv);          // --help: usage, exit 0; bad usage: `ls: …`, exit 2
//       args.get('all');                           // boolean
//       args.positionals.path;                     // string | undefined
//   }
//
// The option keys are those of util.parseArgs (type, short, multiple, default) plus types 'number' / 'integer',
// choices, description, placeholder, validate and complete. Parsing is GNU style (tokenize() of util.parseArgs):
// options and positionals in any order, `--` ends the options, `-rf`, `-n5`, `--name=value`. A command with
// subcommands takes the first positional as the subcommand's name and hands everything after it to the subcommand.
// A `passthrough` positional (the last, variadic one) takes the words after the positionals before it as they are,
// options included (`bash script.sh -v`, `monitor right ls -l`). A word that looks like a negative number (`-1`) is a
// positional unless the command has a digit as a short option.
//
// The logic is Java's (`internal/command`: the parser, the help, completion and the checks of a definition), shared
// by every language (#79, 20.L). This wrapper sends the definition as data and keeps what is JavaScript's: the
// functions in it (validate, complete; called when Java asks), the program's name, the help width, printing and
// exiting, the built-in completions and the error objects.

import native from 'internal/command';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lib/internal/errors';
import { ExitCode } from '/rom/lib/internal/constants';

/**
 * The environment variable that runs a program in completion mode (bash, for a program it cannot read the definition
 * of): `candidates` (the arguments are the words before the one being completed, then that word; parse() prints the
 * candidates, one per line, and exits) or `definition` (parse() prints the definition as a manifest entry and exits).
 */
export const COMPLETE_ENV = 'POLYGLOT_COMPLETE';

/** Set to 1 in completion mode when names starting with a dot are candidates. */
export const COMPLETE_HIDDEN_ENV = 'POLYGLOT_COMPLETE_HIDDEN';

type Definition = CommandDefinition;
type Callback = (...args: never[]) => unknown;

const own = (object: object, key: string): boolean => Object.prototype.hasOwnProperty.call(object, key);

/** A wrong command line: the message without the program name. */
export class UsageError extends Error {
    readonly code = 'ERR_USAGE';
    /** The command (with its subcommands) whose usage applies, e.g. `systemctl start`. */
    readonly command: string;
    readonly usage: string;
    constructor(message: string, command: string, usage: string) {
        super(message);
        this.name = 'UsageError';
        this.command = command;
        this.usage = usage;
    }
}

/** How a definition error's expected type reads in JavaScript. */
const EXPECTED: Record<NativeCommandDefinitionError['expected'] & string, string> = {
    object: 'object',
    list: 'Array',
    string: 'string',
    command: 'a command from util.defineCommand',
};

/**
 * The definition as data for internal/command: a function becomes a marker with its slot in `functions`, null, a
 * command (a subcommand, with its own definition) and other objects become markers, undefined is left out.
 */
function toData(value: unknown, functions: Callback[]): unknown {
    if (value === null) return { $kind: 'null' };
    if (typeof value === 'function') {
        functions.push(value as Callback);
        return { $kind: 'function', slot: functions.length - 1 };
    }
    if (value instanceof CommandImpl) return { $kind: 'command', spec: toData(value.definition, functions) };
    if (Array.isArray(value)) return value.map((item) => toData(item, functions));
    if (typeof value === 'symbol' || typeof value === 'bigint') return { $kind: 'other' };
    if (typeof value !== 'object') return value;
    let prototype = Object.getPrototypeOf(value);
    if (prototype !== Object.prototype && prototype !== null) return { $kind: 'other' };
    let out: Record<string, unknown> = {};
    for (let key of Object.keys(value)) {
        let item = (value as Record<string, unknown>)[key];
        if (item !== undefined) out[key] = toData(item, functions);
    }
    return out;
}

/** Raise what Java found wrong with a definition, naming the value as it is in the definition. */
function raise(definition: unknown, error: NativeCommandDefinitionError): never {
    let value = error.value;
    if (value === null) {
        value = definition;
        for (let key of error.path) value = (value as Record<string | number, unknown> | null | undefined)?.[key];
    }
    if (error.kind === 'type') throw new ERR_INVALID_ARG_TYPE(error.where, EXPECTED[error.expected!]!, value);
    throw new ERR_INVALID_ARG_VALUE(error.where, value, error.reason!);
}

/** Java's map with null for undefined, as JavaScript has it. */
function withUndefined(record: Record<string, unknown>): Record<string, unknown> {
    for (let key of Object.keys(record)) if (record[key] === null) record[key] = undefined;
    return record;
}

function toArgs(data: NativeCommandArgs): ArgsImpl {
    let sub = data.subcommand;
    return new ArgsImpl(withUndefined(data.values), new Set(data.given), withUndefined(data.positionals), data.rest,
        sub === null ? undefined : { name: sub.name, args: toArgs(sub.args) });
}

/** The parsed command line (Args in util.d.ts). */
class ArgsImpl {
    readonly values: Record<string, unknown>;
    readonly positionals: Record<string, unknown>;
    readonly rest: string[];
    readonly subcommand: { name: string; args: ArgsImpl } | undefined;
    #given: Set<string>;

    constructor(values: Record<string, unknown>, given: Set<string>, positionals: Record<string, unknown>,
        rest: string[], subcommand: { name: string; args: ArgsImpl } | undefined) {
        this.values = values;
        this.#given = given;
        this.positionals = positionals;
        this.rest = rest;
        this.subcommand = subcommand;
    }

    /** Whether the option was given on the command line. */
    has(name: string): boolean {
        return this.#given.has(name);
    }

    /** The option's value: what was given, else its default (false for a flag, [] for `multiple`). */
    get(name: string): unknown {
        if (!own(this.values, name)) throw new ERR_INVALID_ARG_VALUE('name', name, 'is not an option of this command');
        return this.values[name];
    }
}

export type ParseOutcome =
    | { ok: true; args: ArgsImpl }
    | { ok: false; help: string; command: string }
    | { ok: false; error: UsageError; command: string };

/** What tab completion knows about the line besides the word being completed. */
interface Context {
    cwd: string;
    words: string[];
    showHidden?: boolean;
}

class CommandImpl {
    readonly definition: Definition;
    #native: NativeCommand;
    #functions: Callback[];
    #data: unknown;

    constructor(definition: Definition) {
        let functions: Callback[] = [];
        let data = toData(definition, functions);
        let defined = native.define(data === undefined ? { $kind: 'null' } : data);
        if (defined.error !== null) raise(definition, defined.error);
        this.definition = definition;
        this.#native = defined.command!;
        this.#functions = functions;
        this.#data = data;
    }

    /** The program's name: the definition's, else the running program's file name. */
    get name(): string {
        if (this.definition.name !== undefined) return this.definition.name;
        let file = process.argv[1] ?? 'program';
        return file.replace(/^.*\//, '').replace(/\.js$/, '');
    }

    get description(): string | undefined {
        return this.definition.description;
    }

    /** `Usage: name [options] <a> [b...]`. */
    usage(prefix = this.name): string {
        return this.#native.usage(prefix);
    }

    /** The generated help: usage, description, arguments, options, commands, examples. */
    help(prefix = this.name, width = helpWidth()): string {
        return this.#native.help(prefix, width);
    }

    /** Parse without printing or exiting: the arguments, the help that was asked for, or the usage error. */
    tryParse(argv: string[] = process.argv.slice(2), prefix = this.name): ParseOutcome {
        if (!Array.isArray(argv)) throw new ERR_INVALID_ARG_TYPE('argv', 'Array', argv);
        let words = argv.map(String);
        let width = helpWidth();
        // Java stops at each validation function it needs a verdict of; the verdicts so far go with the next try.
        let verdicts: (boolean | string)[] = [];
        for (;;) {
            let result = this.#native.tryParse(words, prefix, width, verdicts);
            switch (result.kind) {
                case 'validate': {
                    let verdict = this.#functions[result.slot]!(result.value as never);
                    verdicts.push(verdict === true ? true : typeof verdict === 'string' ? verdict : false);
                    continue;
                }
                case 'ok':
                    return { ok: true, args: toArgs(result.args) };
                case 'help':
                    return { ok: false, help: result.help, command: result.command };
                case 'error':
                    return { ok: false, error: new UsageError(result.message, result.command, result.usage),
                        command: result.command };
            }
        }
    }

    /**
     * Parse the command line (default: the program's arguments). `--help` / `-h` prints the help and ends the program
     * (exit code 0); a wrong command line prints `prog: message` and the usage on stderr and ends it with exit code 2.
     */
    parse(argv: string[] = process.argv.slice(2)): ArgsImpl {
        let mode = process.env[COMPLETE_ENV];
        if (mode === 'candidates' || mode === 'definition') this.#completionMode(mode, argv);
        let outcome = this.tryParse(argv);
        if (outcome.ok) return outcome.args;
        if ('help' in outcome) {
            process.stdout.write(outcome.help + '\n');
            process.exit(0);
        }
        this.#report(outcome.error);
        process.exit(ExitCode.USAGE);
    }

    /** Report a wrong command line found by the program itself (`prog: message`, the usage) and exit with code 2. */
    fail(message: string): never {
        this.#report(new UsageError(message, this.name, this.usage()));
        process.exit(ExitCode.USAGE);
    }

    /** Completion mode: print the candidates for the last word, or the definition, and exit. */
    #completionMode(mode: 'candidates' | 'definition', argv: string[]): never {
        if (mode === 'definition') {
            process.stdout.write(native.manifest(this.#data === undefined ? { $kind: 'null' } : this.#data) + '\n');
        } else {
            let words = argv.map(String);
            let partial = words.pop() ?? '';
            let candidates = this.complete(words, partial, { showHidden: process.env[COMPLETE_HIDDEN_ENV] === '1' });
            if (candidates.length > 0) process.stdout.write(candidates.join('\n') + '\n');
        }
        process.exit(0);
    }

    #report(error: UsageError): void {
        process.stderr.write(`${error.command.split(' ')[0]}: ${error.command.includes(' ')
            ? error.command.slice(error.command.indexOf(' ') + 1) + ': ' : ''}${error.message}\n`);
        process.stderr.write(`${error.usage}\nTry '${error.command} --help' for more information.\n`);
    }

    /**
     * Tab completion: the candidates for `partial`, the word being typed, after `words` (the arguments before it,
     * without the program's name).
     */
    complete(words: string[], partial: string, context: Partial<Context> = {}): string[] {
        let cwd = context.cwd ?? process.cwd();
        let showHidden = context.showHidden;
        let given = words.map(String);
        let result = this.#native.complete(given, partial, undefined);
        if (result.kind === 'call') {
            let candidates = this.#functions[result.slot]!(result.partial as never, { cwd, words: result.words, showHidden } as never);
            result = this.#native.complete(given, partial, Array.isArray(candidates) ? candidates.map(String) : []);
        }
        if (result.kind === 'builtin') {
            let prefix = result.prefix;
            return (require('/rom/lib/internal/completion') as typeof import('/rom/lib/internal/completion'))
                .completeKind(result.builtin, result.partial, { cwd, words: result.words, showHidden })
                .map((value) => prefix + value);
        }
        return result.kind === 'done' ? result.candidates : [];
    }
}

function helpWidth(): number {
    let stdout = process.stdout as { isTTY?: boolean; columns?: number };
    return stdout.isTTY && typeof stdout.columns === 'number' && stdout.columns > 20 ? stdout.columns - 1 : 79;
}

/** util.defineCommand. */
export function defineCommand(definition: CommandDefinition): CommandImpl {
    return new CommandImpl(definition);
}

/** Whether `value` is a command made by defineCommand (bash checks a program's `command` export). */
export function isCommand(value: unknown): value is CommandImpl {
    return value instanceof CommandImpl;
}

export { CommandImpl as Command };
