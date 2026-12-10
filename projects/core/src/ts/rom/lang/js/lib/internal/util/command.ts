// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/util/command.ts — util.defineCommand (#79): one definition of a program's command line drives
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

import { tokenize, Token, OptionTypes } from '/rom/lang/js/lib/internal/util/parse_args';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lang/js/lib/internal/errors';
import { ExitCode } from '/rom/lang/js/lib/internal/constants';

type Definition = CommandDefinition;
type OptionDef = CommandOption;
type PositionalDef = CommandPositional;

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

const BUILTIN_KINDS = ['file', 'directory', 'program', 'device'];

function validateDefinition(definition: Definition, where: string): void {
    if (definition === null || typeof definition !== 'object') throw new ERR_INVALID_ARG_TYPE(where, 'object', definition);
    let options = definition.options ?? {};
    let shorts = new Set<string>();
    for (let name of Object.keys(options)) {
        let option = options[name]!;
        let at = `${where}.options.${name}`;
        if (option === null || typeof option !== 'object') throw new ERR_INVALID_ARG_TYPE(at, 'object', option);
        if (option.type !== undefined && !['string', 'boolean', 'number', 'integer'].includes(option.type)) {
            throw new ERR_INVALID_ARG_VALUE(`${at}.type`, option.type, "must be one of: 'string', 'boolean', 'number', 'integer'");
        }
        if (option.choices !== undefined && (!Array.isArray(option.choices) || option.choices.length === 0)) {
            throw new ERR_INVALID_ARG_VALUE(`${at}.choices`, option.choices, 'must be a non-empty array');
        }
        if (option.short !== undefined) {
            if (typeof option.short !== 'string' || option.short.length !== 1 || option.short === '-') {
                throw new ERR_INVALID_ARG_VALUE(`${at}.short`, option.short, 'must be a single character');
            }
            if (shorts.has(option.short)) throw new ERR_INVALID_ARG_VALUE(`${at}.short`, option.short, 'is used twice');
            shorts.add(option.short);
        }
        checkCompleter(option.complete, `${at}.complete`);
    }
    let positionals = definition.positionals ?? [];
    if (!Array.isArray(positionals)) throw new ERR_INVALID_ARG_TYPE(`${where}.positionals`, 'Array', positionals);
    positionals.forEach((positional, index) => {
        let at = `${where}.positionals[${index}]`;
        if (positional === null || typeof positional !== 'object' || typeof positional.name !== 'string') {
            throw new ERR_INVALID_ARG_TYPE(`${at}.name`, 'string', positional?.name);
        }
        if (positional.variadic && index !== positionals.length - 1) {
            throw new ERR_INVALID_ARG_VALUE(`${at}.variadic`, true, 'is only allowed on the last positional');
        }
        if (positional.passthrough && !positional.variadic) {
            throw new ERR_INVALID_ARG_VALUE(`${at}.passthrough`, true, 'is only allowed on a variadic positional');
        }
        checkCompleter(positional.complete, `${at}.complete`);
    });
    if (definition.subcommands !== undefined) {
        if (positionals.length > 0) {
            throw new ERR_INVALID_ARG_VALUE(`${where}.positionals`, positionals, 'cannot be combined with subcommands');
        }
        for (let name of Object.keys(definition.subcommands)) {
            if (!(definition.subcommands[name] instanceof CommandImpl)) {
                throw new ERR_INVALID_ARG_TYPE(`${where}.subcommands.${name}`, 'a command from util.defineCommand',
                    definition.subcommands[name]);
            }
        }
    }
}

function checkCompleter(complete: unknown, at: string): void {
    if (complete === undefined || typeof complete === 'function') return;
    if (typeof complete !== 'string' || !BUILTIN_KINDS.includes(complete)) {
        throw new ERR_INVALID_ARG_VALUE(at, complete, `must be a function or one of: ${BUILTIN_KINDS.join(', ')}`);
    }
}

/** Whether the option takes a value (every type but boolean; choices make a string option). */
function takesValue(option: OptionDef): boolean {
    return option.choices !== undefined || (option.type !== undefined && option.type !== 'boolean');
}

function placeholderOf(def: OptionDef | PositionalDef, fallback: string): string {
    if (def.placeholder !== undefined) return def.placeholder;
    if (def.choices !== undefined && def.choices.join('|').length <= 24) return def.choices.join('|');
    if (def.type === 'number' || def.type === 'integer') return 'n';
    return fallback;
}

/** Convert and check one value of an option or positional; returns the value or a message. */
function convert(def: OptionDef | PositionalDef, raw: string, what: string): { value: unknown } | { error: string } {
    let value: unknown = raw;
    if (def.type === 'number' || def.type === 'integer') {
        let n = raw.trim() === '' ? NaN : Number(raw);
        if (Number.isNaN(n)) return { error: `${what}: '${raw}' is not a number` };
        if (def.type === 'integer' && !Number.isInteger(n)) return { error: `${what}: '${raw}' is not an integer` };
        if (def.min !== undefined && n < def.min) return { error: `${what}: must be at least ${def.min}, got ${raw}` };
        if (def.max !== undefined && n > def.max) return { error: `${what}: must be at most ${def.max}, got ${raw}` };
        value = n;
    }
    if (def.choices !== undefined && !def.choices.includes(raw)) {
        return { error: `${what}: '${raw}' is not one of ${def.choices.join(', ')}` };
    }
    if (typeof def.validate === 'function') {
        let verdict = def.validate(value as never);
        if (verdict !== true) {
            return { error: `${what}: ${typeof verdict === 'string' && verdict !== '' ? verdict : `'${raw}' is not valid`}` };
        }
    }
    return { value };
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
    #help: OptionDef | undefined;

    constructor(definition: Definition) {
        validateDefinition(definition, 'definition');
        this.definition = definition;
        let options = definition.options ?? {};
        let shortTaken = Object.keys(options).some((name) => options[name]!.short === 'h');
        this.#help = own(options, 'help') ? undefined
            : { type: 'boolean', short: shortTaken ? undefined : 'h', description: 'Show this help and exit' };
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

    /** The options including the built-in --help. */
    #options(): Record<string, OptionDef> {
        let options = this.definition.options ?? {};
        return this.#help === undefined ? options : { ...options, help: this.#help };
    }

    #types(): OptionTypes {
        let types: OptionTypes = {};
        let options = this.#options();
        for (let name of Object.keys(options)) {
            let option = options[name]!;
            types[name] = { type: takesValue(option) ? 'string' : 'boolean', short: option.short };
        }
        return types;
    }

    /** `Usage: name [options] <a> [b...]`. */
    usage(prefix = this.name): string {
        let parts = [prefix];
        let options = this.definition.options ?? {};
        if (Object.keys(options).length > 0) parts.push('[options]');
        for (let positional of this.definition.positionals ?? []) {
            let name = positional.placeholder ?? positional.name;
            let dots = positional.variadic ? '...' : '';
            parts.push(positional.required ? `<${name}>${dots}` : `[${name}${dots}]`);
        }
        if (this.definition.subcommands !== undefined) parts.push('<command> [args...]');
        return `Usage: ${parts.join(' ')}`;
    }

    /** The generated help: usage, description, arguments, options, commands, examples. */
    help(prefix = this.name, width = helpWidth()): string {
        let out: string[] = [this.usage(prefix)];
        if (this.definition.description !== undefined) out.push('', ...wrap(this.definition.description, width));
        let rows = (title: string, entries: [string, string][]) => {
            if (entries.length === 0) return;
            out.push('', `${title}:`);
            let column = Math.min(Math.max(...entries.map(([left]) => left.length)) + 4, Math.floor(width / 2));
            for (let [left, text] of entries) {
                let lines = wrap(text, Math.max(width - column, 12));
                if (left.length + 2 + 2 > column) {
                    out.push(`  ${left}`);
                    for (let line of lines) out.push(' '.repeat(column) + line);
                } else {
                    out.push((`  ${left}`.padEnd(column) + (lines[0] ?? '')).replace(/ +$/, ''));
                    for (let line of lines.slice(1)) out.push(' '.repeat(column) + line);
                }
            }
        };
        rows('Arguments', (this.definition.positionals ?? []).filter((p) => p.description !== undefined || p.choices)
            .map((p) => [p.placeholder ?? p.name, describe(p)]));
        let options = this.#options();
        rows('Options', Object.keys(options).map((name) => {
            let option = options[name]!;
            let left = (option.short !== undefined ? `-${option.short}, ` : '    ') + `--${name}`;
            if (takesValue(option)) left += ` <${placeholderOf(option, 'value')}>`;
            return [left, describe(option)];
        }));
        let subcommands = this.definition.subcommands ?? {};
        rows('Commands', Object.keys(subcommands).map((name) => {
            let sub = subcommands[name] as unknown as CommandImpl;
            return [name, sub.definition.description ?? ''];
        }));
        if (this.definition.examples !== undefined && this.definition.examples.length > 0) {
            out.push('', 'Examples:');
            for (let example of this.definition.examples) out.push(`  ${example}`);
        }
        if (Object.keys(subcommands).length > 0) out.push('', `Run '${prefix} <command> --help' for a command's options.`);
        return out.join('\n');
    }

    /** Parse without printing or exiting: the arguments, the help that was asked for, or the usage error. */
    tryParse(argv: string[] = process.argv.slice(2), prefix = this.name): ParseOutcome {
        if (!Array.isArray(argv)) throw new ERR_INVALID_ARG_TYPE('argv', 'Array', argv);
        let fail = (message: string): ParseOutcome =>
            ({ ok: false, error: new UsageError(message, prefix, this.usage(prefix)), command: prefix });
        let options = this.#options();
        let types = this.#types();
        let tokens: Token[] = tokenize(argv.map(String), types);
        let values: Record<string, unknown> = {};
        let given = new Set<string>();
        let positionalValues: string[] = [];
        let subcommands = this.definition.subcommands;
        let passIndex = passthroughIndex(this.definition);
        let digitShort = Object.keys(types).some((name) => /^\d$/.test(types[name]!.short ?? ''));
        let numberIndex = -1;

        for (let token of tokens) {
            if (token.kind === 'option-terminator') continue;
            if (token.kind === 'option' && token.index === numberIndex) continue;
            if (token.kind === 'option' && !digitShort && !token.rawName.startsWith('--')
                && /^-\d+(\.\d+)?$/.test(argv[token.index]!)) {
                // `-1`: a negative number. Its digits are one token each; the first stands for the word.
                numberIndex = token.index;
                token = { kind: 'positional', index: token.index, value: argv[token.index]! };
            }
            if (token.kind === 'positional') {
                if (passIndex >= 0 && positionalValues.length === passIndex) {
                    positionalValues.push(...argv.slice(token.index));
                    break;
                }
                if (subcommands !== undefined && positionalValues.length === 0) {
                    let name = token.value;
                    if (!own(subcommands, name)) return fail(`unknown command '${name}'`);
                    // Options before the subcommand's name are checked first (and --help is this level's).
                    this.#defaults(values, given, options);
                    if (values.help === true && this.#help !== undefined) return { ok: false, help: this.help(prefix), command: prefix };
                    let rest = argv.slice(token.index + 1);
                    let sub = subcommands[name] as unknown as CommandImpl;
                    let outcome = sub.tryParse(rest, `${prefix} ${name}`);
                    if (!outcome.ok) return outcome;
                    return { ok: true, args: new ArgsImpl(values, given, {}, [], { name, args: outcome.args }) };
                }
                positionalValues.push(token.value);
                if (passIndex >= 0 && positionalValues.length === passIndex) {
                    positionalValues.push(...argv.slice(token.index + 1));
                    break;
                }
                continue;
            }
            let option = own(options, token.name) ? options[token.name] : undefined;
            if (option === undefined) return fail(`unknown option '${token.rawName}'`);
            let display = token.rawName.startsWith('--') ? token.rawName : `-${option.short}`;
            if (!takesValue(option)) {
                if (token.value !== undefined && token.inlineValue) return fail(`option '${display}' does not take a value`);
                values[token.name] = true;
                given.add(token.name);
                continue;
            }
            if (token.value === undefined) return fail(`option '${display}' needs a value`);
            if (!token.inlineValue && token.value.length > 1 && token.value.startsWith('-')
                && !((option.type === 'number' || option.type === 'integer') && !Number.isNaN(Number(token.value)))) {
                return fail(`option '${display}' needs a value (to pass one starting with '-', use ${token.rawName.startsWith('--') ? `${display}=${token.value}` : `--${token.name}=${token.value}`})`);
            }
            let converted = convert(option, token.value, `option '${display}'`);
            if ('error' in converted) return fail(converted.error);
            if (option.multiple) {
                let list = (values[token.name] as unknown[] | undefined) ?? [];
                list.push(converted.value);
                values[token.name] = list;
            } else {
                values[token.name] = converted.value;
            }
            given.add(token.name);
        }

        this.#defaults(values, given, options);
        if (values.help === true && this.#help !== undefined) return { ok: false, help: this.help(prefix), command: prefix };

        // Positionals, in order; a variadic last one takes the rest.
        let defs = this.definition.positionals ?? [];
        let positionals: Record<string, unknown> = {};
        let index = 0;
        for (let def of defs) {
            if (def.variadic) {
                let list: unknown[] = [];
                for (; index < positionalValues.length; index++) {
                    let converted = convert(def, positionalValues[index]!, def.placeholder ?? def.name);
                    if ('error' in converted) return fail(converted.error);
                    list.push(converted.value);
                }
                if (def.required && list.length === 0) return fail(`missing argument <${def.placeholder ?? def.name}>`);
                positionals[def.name] = list;
                continue;
            }
            if (index >= positionalValues.length) {
                if (def.required) return fail(`missing argument <${def.placeholder ?? def.name}>`);
                positionals[def.name] = undefined;
                continue;
            }
            let converted = convert(def, positionalValues[index]!, def.placeholder ?? def.name);
            if ('error' in converted) return fail(converted.error);
            positionals[def.name] = converted.value;
            index++;
        }
        if (index < positionalValues.length) return fail(`unexpected argument '${positionalValues[index]}'`);
        return { ok: true, args: new ArgsImpl(values, given, positionals, positionalValues, undefined) };
    }

    /** Defaults for the options not given (false for flags, [] for `multiple`). */
    #defaults(values: Record<string, unknown>, given: Set<string>, options: Record<string, OptionDef>): void {
        for (let name of Object.keys(options)) {
            if (given.has(name)) continue;
            let option = options[name]!;
            if (option.default !== undefined) {
                values[name] = Array.isArray(option.default) ? option.default.slice() : option.default;
            } else if (option.multiple) {
                values[name] = [];
            } else {
                values[name] = takesValue(option) ? undefined : false;
            }
        }
    }

    /**
     * Parse the command line (default: the program's arguments). `--help` / `-h` prints the help and ends the program
     * (exit code 0); a wrong command line prints `prog: message` and the usage on stderr and ends it with exit code 2.
     */
    parse(argv: string[] = process.argv.slice(2)): ArgsImpl {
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
        let ctx: Context = { cwd: context.cwd ?? process.cwd(), words, showHidden: context.showHidden };
        let options = this.#options();
        let types = this.#types();
        let pending: OptionDef | undefined;
        let afterTerminator = false;
        let positionals = 0;
        let seen = new Set<string>();
        let passIndex = passthroughIndex(this.definition);
        let passing = () => passIndex >= 0 && positionals >= passIndex && (passIndex > 0 || positionals > 0);
        for (let i = 0; i < words.length; i++) {
            let word = words[i]!;
            if (pending !== undefined) { pending = undefined; continue; }
            if (passing()) { positionals++; continue; }
            if (afterTerminator || !word.startsWith('-') || word === '-' || /^-\d/.test(word)) {
                if (this.definition.subcommands !== undefined && positionals === 0 && own(this.definition.subcommands, word)) {
                    let sub = this.definition.subcommands[word] as unknown as CommandImpl;
                    return sub.complete(words.slice(i + 1), partial, ctx);
                }
                positionals++;
                continue;
            }
            if (word === '--') { afterTerminator = true; continue; }
            if (word.startsWith('--')) {
                let name = word.slice(2).split('=')[0]!;
                seen.add(name);
                if (!word.includes('=') && own(options, name) && takesValue(options[name]!)) pending = options[name];
                continue;
            }
            // A short option or group: the last one may take the next word.
            for (let j = 1; j < word.length; j++) {
                let name = Object.keys(types).find((key) => types[key]!.short === word[j]);
                if (name === undefined) continue;
                seen.add(name);
                if (takesValue(options[name]!)) {
                    if (j === word.length - 1) pending = options[name];
                    break;
                }
            }
        }
        if (pending !== undefined) return completeValue(pending, partial, ctx, false);
        if (passing()) afterTerminator = true;
        if (!afterTerminator && partial.startsWith('--') && partial.includes('=')) {
            let name = partial.slice(2, partial.indexOf('='));
            let option = own(options, name) ? options[name] : undefined;
            if (option === undefined || !takesValue(option)) return [];
            let prefix = partial.slice(0, partial.indexOf('=') + 1);
            return completeValue(option, partial.slice(prefix.length), ctx, false).map((value) => prefix + value);
        }
        if (!afterTerminator && partial.startsWith('-')) {
            let out: string[] = [];
            for (let name of Object.keys(options)) {
                let option = options[name]!;
                if (seen.has(name) && !option.multiple) continue;
                let long = `--${name}` + (takesValue(option) ? '=' : '');
                if (long.startsWith(partial)) out.push(long);
                if (partial.length <= 2 && option.short !== undefined && `-${option.short}`.startsWith(partial)) {
                    out.push(`-${option.short}`);
                }
            }
            return out.sort();
        }
        if (this.definition.subcommands !== undefined && positionals === 0) {
            return Object.keys(this.definition.subcommands).filter((name) => name.startsWith(partial)).sort();
        }
        let defs = this.definition.positionals ?? [];
        let def = positionals < defs.length ? defs[positionals] : defs[defs.length - 1]?.variadic ? defs[defs.length - 1] : undefined;
        if (def === undefined) return [];
        return completeValue(def, partial, ctx, true);
    }
}

/** The index of the passthrough positional, or -1. */
function passthroughIndex(definition: Definition): number {
    let positionals = definition.positionals ?? [];
    let last = positionals.length - 1;
    return last >= 0 && positionals[last]!.passthrough ? last : -1;
}

function describe(def: OptionDef | PositionalDef): string {
    let text = def.description ?? '';
    if (def.choices !== undefined && placeholderOf({ ...def, placeholder: undefined }, '') !== def.choices.join('|')) {
        text += `${text === '' ? '' : ' '}(one of: ${def.choices.join(', ')})`;
    }
    let fallback = (def as OptionDef).default;
    if (fallback !== undefined && fallback !== false && !(Array.isArray(fallback) && fallback.length === 0)) {
        text += `${text === '' ? '' : ' '}(default: ${Array.isArray(fallback) ? fallback.join(', ') : String(fallback)})`;
    }
    return text;
}

/** Candidates for a value: choices, a built-in kind, the definition's function; files for a plain positional. */
function completeValue(def: OptionDef | PositionalDef, partial: string, ctx: Context, positional: boolean): string[] {
    let candidates: string[];
    if (def.choices !== undefined) {
        candidates = def.choices.slice();
    } else if (typeof def.complete === 'function') {
        let result = def.complete(partial, ctx);
        candidates = Array.isArray(result) ? result.map(String) : [];
    } else if (typeof def.complete === 'string') {
        return (require('/rom/lang/js/lib/internal/completion') as typeof import('/rom/lang/js/lib/internal/completion'))
            .completeKind(def.complete, partial, ctx);
    } else if (positional && (def.type === undefined || def.type === 'string')) {
        return (require('/rom/lang/js/lib/internal/completion') as typeof import('/rom/lang/js/lib/internal/completion'))
            .completeKind('file', partial, ctx);
    } else {
        return [];
    }
    return candidates.filter((candidate) => candidate.startsWith(partial)).sort();
}

function helpWidth(): number {
    let stdout = process.stdout as { isTTY?: boolean; columns?: number };
    return stdout.isTTY && typeof stdout.columns === 'number' && stdout.columns > 20 ? stdout.columns - 1 : 79;
}

/** Break `text` into lines of at most `width` characters (at spaces; explicit newlines are kept). */
export function wrap(text: string, width: number): string[] {
    let lines: string[] = [];
    for (let paragraph of text.split('\n')) {
        let line = '';
        for (let word of paragraph.split(/ +/)) {
            if (line === '') line = word;
            else if (line.length + 1 + word.length <= width) line += ' ' + word;
            else { lines.push(line); line = word; }
        }
        lines.push(line);
    }
    return lines;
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
