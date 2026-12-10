// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/util/parse_args.ts — Node's util.parseArgs (lib/internal/util/parse_args): GNU-style options
// (`--name`, `--name=value`, `-n`, `-n value`, `-nvalue`, short groups `-abc`), `--` ends the options, positionals in
// any order, `--no-name` with allowNegative, tokens. util.defineCommand builds on tokenize().

import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lang/js/lib/internal/errors';

export interface ParseArgsOptionConfig {
    type: 'string' | 'boolean';
    short?: string;
    multiple?: boolean;
    default?: string | boolean | string[] | boolean[];
}

export interface ParseArgsConfig {
    args?: string[];
    options?: Record<string, ParseArgsOptionConfig>;
    strict?: boolean;
    allowPositionals?: boolean;
    allowNegative?: boolean;
    tokens?: boolean;
}

export type Token =
    | { kind: 'option'; name: string; rawName: string; index: number; value: string | undefined; inlineValue: boolean | undefined }
    | { kind: 'positional'; index: number; value: string }
    | { kind: 'option-terminator'; index: number };

class ParseArgsError extends TypeError {
    readonly code: string;
    constructor(code: string, message: string) {
        super(message);
        this.code = code;
        this.name = 'TypeError';
    }
}

export class ERR_PARSE_ARGS_INVALID_OPTION_VALUE extends ParseArgsError {
    constructor(message: string) { super('ERR_PARSE_ARGS_INVALID_OPTION_VALUE', message); }
}

export class ERR_PARSE_ARGS_UNKNOWN_OPTION extends ParseArgsError {
    constructor(option: string, allowPositionals: boolean) {
        let suggestion = allowPositionals
            ? `. To specify a positional argument starting with a '-', place it at the end of the command after '--', as in '-- ${JSON.stringify(option)}`
            : '';
        super('ERR_PARSE_ARGS_UNKNOWN_OPTION', `Unknown option '${option}'${suggestion}`);
    }
}

export class ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL extends ParseArgsError {
    constructor(positional: string) {
        super('ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL',
            `Unexpected argument '${positional}'. This command does not take positional arguments`);
    }
}

const own = (object: object, key: string): boolean => Object.prototype.hasOwnProperty.call(object, key);

/** The option configs by long name, as tokenize() needs them (just type and short). */
export type OptionTypes = Record<string, { type: 'string' | 'boolean'; short?: string }>;

function longForShort(short: string, options: OptionTypes): string {
    for (let name of Object.keys(options)) if (options[name]!.short === short) return name;
    return short;
}

function typeOf(name: string, options: OptionTypes): 'string' | 'boolean' | undefined {
    return own(options, name) ? options[name]!.type : undefined;
}

const isLoneShort = (arg: string) => arg.length === 2 && arg[0] === '-' && arg[1] !== '-';
const isLoneLong = (arg: string) => arg.length > 2 && arg.startsWith('--') && !arg.includes('=', 3);
const isLongAndValue = (arg: string) => arg.length > 2 && arg.startsWith('--') && arg.includes('=', 3);
const isOptionLike = (arg: string | undefined) => arg !== undefined && arg.length > 1 && arg[0] === '-';

function isShortGroup(arg: string, options: OptionTypes): boolean {
    if (arg.length <= 2 || arg[0] !== '-' || arg[1] === '-') return false;
    return typeOf(longForShort(arg[1]!, options), options) !== 'string';
}

function isShortAndValue(arg: string, options: OptionTypes): boolean {
    if (arg.length <= 2 || arg[0] !== '-' || arg[1] === '-') return false;
    return typeOf(longForShort(arg[1]!, options), options) === 'string';
}

/**
 * Split `args` into tokens: options (with the value a string option takes from the next argument), positionals and
 * the `--` terminator. Unknown options are tokens like any other (the caller decides about strictness).
 */
export function tokenize(args: string[], options: OptionTypes): Token[] {
    let tokens: Token[] = [];
    let index = -1;
    let remaining = args.slice();
    let groupCount = 0;
    while (remaining.length > 0) {
        let arg = remaining.shift()!;
        let next = remaining[0];
        if (groupCount > 0) groupCount--; else index++;

        if (arg === '--') {
            tokens.push({ kind: 'option-terminator', index });
            for (let rest of remaining) tokens.push({ kind: 'positional', index: ++index, value: rest });
            break;
        }
        if (isLoneShort(arg)) {
            let name = longForShort(arg[1]!, options);
            let value: string | undefined;
            let inlineValue: boolean | undefined;
            if (typeOf(name, options) === 'string' && next !== undefined) {
                value = remaining.shift();
                inlineValue = false;
            }
            tokens.push({ kind: 'option', name, rawName: arg, index, value, inlineValue });
            if (value !== undefined) index++;
            continue;
        }
        if (isShortGroup(arg, options)) {
            let expanded: string[] = [];
            for (let i = 1; i < arg.length; i++) {
                let short = arg[i]!;
                if (typeOf(longForShort(short, options), options) !== 'string' || i === arg.length - 1) {
                    expanded.push(`-${short}`);
                } else {
                    expanded.push(`-${arg.slice(i)}`);
                    break;
                }
            }
            remaining.unshift(...expanded);
            groupCount = expanded.length;
            continue;
        }
        if (isShortAndValue(arg, options)) {
            let name = longForShort(arg[1]!, options);
            tokens.push({ kind: 'option', name, rawName: `-${arg[1]}`, index, value: arg.slice(2), inlineValue: true });
            continue;
        }
        if (isLoneLong(arg)) {
            let name = arg.slice(2);
            let value: string | undefined;
            let inlineValue: boolean | undefined;
            if (typeOf(name, options) === 'string' && next !== undefined) {
                value = remaining.shift();
                inlineValue = false;
            }
            tokens.push({ kind: 'option', name, rawName: arg, index, value, inlineValue });
            if (value !== undefined) index++;
            continue;
        }
        if (isLongAndValue(arg)) {
            let eq = arg.indexOf('=');
            tokens.push({ kind: 'option', name: arg.slice(2, eq), rawName: arg.slice(0, eq), index,
                value: arg.slice(eq + 1), inlineValue: true });
            continue;
        }
        tokens.push({ kind: 'positional', index, value: arg });
    }
    return tokens;
}

function validateConfig(options: Record<string, ParseArgsOptionConfig>): void {
    for (let name of Object.keys(options)) {
        let option = options[name]!;
        if (option === null || typeof option !== 'object') {
            throw new ERR_INVALID_ARG_TYPE(`options.${name}`, 'object', option);
        }
        if (option.type !== 'string' && option.type !== 'boolean') {
            throw new ERR_INVALID_ARG_VALUE(`options.${name}.type`, option.type, "must be one of: 'string', 'boolean'");
        }
        if (own(option, 'short')) {
            if (typeof option.short !== 'string') throw new ERR_INVALID_ARG_TYPE(`options.${name}.short`, 'string', option.short);
            if (option.short.length !== 1) {
                throw new ERR_INVALID_ARG_VALUE(`options.${name}.short`, option.short, 'must be a single character');
            }
        }
        if (own(option, 'multiple') && typeof option.multiple !== 'boolean') {
            throw new ERR_INVALID_ARG_TYPE(`options.${name}.multiple`, 'boolean', option.multiple);
        }
        if (own(option, 'default') && option.default !== undefined) {
            let value = option.default;
            let ok = option.multiple
                ? Array.isArray(value) && (value as unknown[]).every((v) => typeof v === option.type)
                : typeof value === option.type;
            if (!ok) {
                throw new ERR_INVALID_ARG_TYPE(`options.${name}.default`,
                    option.multiple ? `${option.type === 'string' ? 'String' : 'Boolean'}Array` : option.type, value);
            }
        }
    }
}

/** `-f, --foo <value>` or `--foo`, as Node's messages show an option. */
function describeOption(token: Extract<Token, { kind: 'option' }>, options: OptionTypes, valueHint = ''): string {
    let short = own(options, token.name) ? options[token.name]!.short : undefined;
    let prefix = short !== undefined ? `-${short}, ` : '';
    return `'${prefix}--${token.name}${valueHint}'`;
}

function checkToken(token: Extract<Token, { kind: 'option' }>, options: OptionTypes, allowPositionals: boolean,
    allowNegative: boolean): void {
    let name = token.name;
    let negated = allowNegative && name.startsWith('no-') && typeOf(name.slice(3), options) === 'boolean';
    if (!own(options, name) && !negated) {
        throw new ERR_PARSE_ARGS_UNKNOWN_OPTION(token.rawName, allowPositionals);
    }
    if (negated) {
        if (token.inlineValue) {
            let positive = { ...token, name: name.slice(3) };
            throw new ERR_PARSE_ARGS_INVALID_OPTION_VALUE(`Option ${describeOption(positive, options)} does not take an argument`);
        }
        return;
    }
    let type = options[name]!.type;
    if (type === 'string' && typeof token.value !== 'string') {
        throw new ERR_PARSE_ARGS_INVALID_OPTION_VALUE(`Option ${describeOption(token, options, ' <value>')} argument missing`);
    }
    if (type === 'string' && !token.inlineValue && isOptionLike(token.value)) {
        throw new ERR_PARSE_ARGS_INVALID_OPTION_VALUE(
            `Option '${token.rawName}' argument is ambiguous.\n` +
            `Did you forget to specify the option argument for '${token.rawName}'?\n` +
            `To specify an option argument starting with a dash use '${token.rawName.startsWith('--') ? `${token.rawName}=-XYZ` : `--${name}=-XYZ' or '${token.rawName}-XYZ`}'.`);
    }
    if (type === 'boolean' && token.value !== undefined) {
        throw new ERR_PARSE_ARGS_INVALID_OPTION_VALUE(`Option ${describeOption(token, options)} does not take an argument`);
    }
}

function store(values: Record<string, unknown>, name: string, value: unknown, multiple: boolean): void {
    if (name === '__proto__') return;
    if (multiple) {
        if (values[name] === undefined) values[name] = [value];
        else (values[name] as unknown[]).push(value);
    } else {
        values[name] = value;
    }
}

/** Node's util.parseArgs. */
export function parseArgs(config: ParseArgsConfig = {}): { values: Record<string, unknown>; positionals: string[]; tokens?: Token[] } {
    if (config === null || typeof config !== 'object') throw new ERR_INVALID_ARG_TYPE('config', 'object', config);
    let args = config.args ?? process.argv.slice(2);
    if (!Array.isArray(args)) throw new ERR_INVALID_ARG_TYPE('args', 'Array', args);
    let strict = config.strict ?? true;
    let allowPositionals = config.allowPositionals ?? !strict;
    let allowNegative = config.allowNegative ?? false;
    let returnTokens = config.tokens ?? false;
    let options = config.options ?? {};
    if (options === null || typeof options !== 'object') throw new ERR_INVALID_ARG_TYPE('options', 'object', options);
    validateConfig(options);

    let tokens = tokenize(args, options);
    let values: Record<string, unknown> = Object.create(null);
    let positionals: string[] = [];
    for (let token of tokens) {
        if (token.kind === 'option') {
            if (strict) checkToken(token, options, allowPositionals, allowNegative);
            let name = token.name;
            let value: unknown = token.value ?? true;
            // `--no-foo` is foo = false (in non-strict mode also for an unknown foo, as in Node).
            if (allowNegative && name.startsWith('no-') && !own(options, name) && token.value === undefined
                && (typeOf(name.slice(3), options) === 'boolean' || !strict && !own(options, name.slice(3)))) {
                name = name.slice(3);
                value = false;
            }
            let multiple = own(options, name) && options[name]!.multiple === true;
            store(values, name, value, multiple);
        } else if (token.kind === 'positional') {
            if (!allowPositionals) throw new ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL(token.value);
            positionals.push(token.value);
        }
    }
    for (let name of Object.keys(options)) {
        let option = options[name]!;
        if (values[name] === undefined && option.default !== undefined) {
            values[name] = Array.isArray(option.default) ? option.default.slice() : option.default;
        }
    }
    let result: { values: Record<string, unknown>; positionals: string[]; tokens?: Token[] } = { values, positionals };
    if (returnTokens) result.tokens = tokens;
    return result;
}
