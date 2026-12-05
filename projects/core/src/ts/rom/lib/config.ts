// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/config.ts — per-program configuration in /etc/<name>.json (M4, #69).
//
// A program or module defines its schema once (`config.define('gps', { timeout: { type: 'number', default: 2 } })`)
// and reads and writes its values through the returned `Config`; the `config` program addresses a value as
// `<name>.<key>`. Only values that were set are stored (defaults live in the schema), the file is read on every
// access so edits by hand count, and a change is announced on the computer's event bus as `config_change`
// (`system.emit`), so listeners of any program on the same computer hear it and go away with their thread.

import fs from 'fs';
import system from 'system';
import { validateFunction, validateObject, validateString } from '/rom/lib/internal/validators';

export const ETC = '/etc';

const NAME_RE = /^[A-Za-z][A-Za-z0-9_-]*$/;
const KEY_RE = /^[A-Za-z_][A-Za-z0-9_-]*$/;
const EVENT = 'config_change';

export class ConfigError extends Error {
    readonly code: 'ERR_CONFIG_UNKNOWN' | 'ERR_CONFIG_INVALID';

    constructor(code: ConfigError['code'], message: string) {
        super(message);
        this.name = 'ConfigError';
        this.code = code;
    }
}

const defined = new Map<string, Config>();

function clone<T>(value: T): T {
    return value === undefined ? value : JSON.parse(JSON.stringify(value));
}

function sameValue(a: unknown, b: unknown): boolean {
    return JSON.stringify(a) === JSON.stringify(b);
}

function isPlainObject(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function typeName(value: unknown): string {
    return value === null ? 'null' : Array.isArray(value) ? 'array' : typeof value;
}

/** The problem with `value` as a `kind` (`'string'`, `'number'`, `'boolean'`), or `null`. */
function checkKind(value: unknown, kind: string): string | null {
    return typeof value === kind ? null : `expected a ${kind}, got ${typeName(value)}`;
}

/** Why `value` does not fit `option`, or `null` if it does. */
function problem(option: ConfigOption, value: unknown): string | null {
    let error: string | null = null;
    switch (option.type) {
        case 'string': case 'number': case 'boolean':
            error = checkKind(value, option.type);
            if (error === null && option.type === 'number') {
                let n = value as number;
                if (!Number.isFinite(n)) error = 'expected a finite number';
                else if (option.integer && !Number.isInteger(n)) error = 'expected an integer';
                else if (option.min !== undefined && n < option.min) error = `must be at least ${option.min}`;
                else if (option.max !== undefined && n > option.max) error = `must be at most ${option.max}`;
            }
            break;
        case 'array':
            if (!Array.isArray(value)) { error = `expected an array, got ${typeName(value)}`; break; }
            if (option.items !== undefined) {
                for (let item of value) {
                    let bad = checkKind(item, option.items);
                    if (bad !== null) { error = `items: ${bad}`; break; }
                }
            }
            break;
        case 'object':
            if (!isPlainObject(value)) { error = `expected an object, got ${typeName(value)}`; break; }
            if (option.values !== undefined) {
                for (let key of Object.keys(value)) {
                    let bad = checkKind(value[key], option.values);
                    if (bad !== null) { error = `${key}: ${bad}`; break; }
                }
            }
            break;
        case 'any':
            break;
    }
    if (error === null && option.enum !== undefined && !option.enum.some((allowed) => sameValue(allowed, value))) {
        error = `must be one of ${option.enum.map((v) => JSON.stringify(v)).join(', ')}`;
    }
    if (error === null && option.validate !== undefined) {
        let custom = option.validate(value);
        if (typeof custom === 'string') error = custom;
    }
    return error;
}

function checkSchema(name: string, schema: ConfigSchema): void {
    validateObject(schema, 'schema');
    for (let key of Object.keys(schema)) {
        let option = schema[key]!;
        if (!KEY_RE.test(key)) throw new ConfigError('ERR_CONFIG_INVALID', `${name}.${key}: invalid key name`);
        if (!['string', 'number', 'boolean', 'array', 'object', 'any'].includes(option?.type)) {
            throw new ConfigError('ERR_CONFIG_INVALID', `${name}.${key}: unknown type ${JSON.stringify(option?.type)}`);
        }
        let bad = problem(option, option.default);
        if (bad !== null) throw new ConfigError('ERR_CONFIG_INVALID', `${name}.${key}: invalid default: ${bad}`);
    }
}

function fileOf(name: string): string {
    return `${ETC}/${name}.json`;
}

function readStored(name: string): Record<string, unknown> {
    let text: string;
    try {
        text = fs.readFileSync(fileOf(name), 'utf8');
    } catch (error: any) {
        if (error?.code === 'ENOENT') return {};
        throw error;
    }
    let parsed: unknown;
    try { parsed = JSON.parse(text); } catch { return {}; }
    return isPlainObject(parsed) ? parsed : {};
}

function writeStored(name: string, stored: Record<string, unknown>): void {
    if (Object.keys(stored).length === 0) {
        try { fs.rmSync(fileOf(name)); } catch (error: any) { if (error?.code !== 'ENOENT') throw error; }
        return;
    }
    fs.mkdirSync(ETC, { recursive: true });
    fs.writeFileSync(fileOf(name), JSON.stringify(stored, null, 2) + '\n');
}

export class Config {
    readonly name: string;
    readonly schema: Readonly<ConfigSchema>;

    constructor(name: string, schema: ConfigSchema) {
        this.name = name;
        this.schema = Object.freeze({ ...schema });
    }

    #option(key: string): ConfigOption {
        validateString(key, 'key');
        if (!Object.prototype.hasOwnProperty.call(this.schema, key)) {
            throw new ConfigError('ERR_CONFIG_UNKNOWN', `${this.name}.${key}: unknown key`);
        }
        return this.schema[key]!;
    }

    /** The value of `key`: the stored one if it is still valid, else the default. */
    get(key: string): any {
        let option = this.#option(key);
        let stored = readStored(this.name);
        if (Object.prototype.hasOwnProperty.call(stored, key) && problem(option, stored[key]) === null) {
            return clone(stored[key]);
        }
        return clone(option.default);
    }

    /** Whether `key` has a stored (valid) value of its own. */
    has(key: string): boolean {
        let option = this.#option(key);
        let stored = readStored(this.name);
        return Object.prototype.hasOwnProperty.call(stored, key) && problem(option, stored[key]) === null;
    }

    /** Store `value` for `key` after validating it; emits a change if the effective value changed. */
    set(key: string, value: unknown): void {
        let option = this.#option(key);
        let bad = problem(option, value);
        if (bad !== null) throw new ConfigError('ERR_CONFIG_INVALID', `${this.name}.${key}: ${bad}`);
        let oldValue = this.get(key);
        let stored = readStored(this.name);
        stored[key] = clone(value);
        writeStored(this.name, stored);
        this.#announce(key, oldValue);
    }

    /** Forget the stored value of `key`, so the default applies again. */
    unset(key: string): void {
        this.#option(key);
        let oldValue = this.get(key);
        let stored = readStored(this.name);
        if (!Object.prototype.hasOwnProperty.call(stored, key)) return;
        delete stored[key];
        writeStored(this.name, stored);
        this.#announce(key, oldValue);
    }

    /** The keys of the schema. */
    keys(): string[] {
        return Object.keys(this.schema);
    }

    /** Every key with its effective value. */
    all(): Record<string, any> {
        let out: Record<string, any> = {};
        for (let key of this.keys()) out[key] = this.get(key);
        return out;
    }

    #announce(key: string, oldValue: unknown): void {
        let value = this.get(key);
        if (sameValue(value, oldValue)) return;
        let change: ConfigChange = { name: this.name, key, path: `${this.name}.${key}`, value, oldValue };
        system.emit(EVENT as any, change as any);
    }

    on(event: 'change', listener: (change: ConfigChange) => void): this {
        return listen(event, listener, (change) => change.name === this.name, this);
    }

    once(event: 'change', listener: (change: ConfigChange) => void): this {
        validateFunction(listener, 'listener');
        let wrapper = (change: ConfigChange) => {
            if (change.name !== this.name) return;
            system.off(EVENT as any, wrapper as any);
            listener(change);
        };
        system.on(EVENT as any, wrapper as any);
        return this;
    }

    off(event: 'change', listener: (change: ConfigChange) => void): this {
        return unlisten(event, listener, this);
    }
}

// The bus listener a user listener was registered as, so that off() can find it.
const wrappers = new WeakMap<Function, Array<(change: ConfigChange) => void>>();

function listen<T>(event: string, listener: (change: ConfigChange) => void, filter: (change: ConfigChange) => boolean,
                   self: T): T {
    if (event !== 'change') throw new ConfigError('ERR_CONFIG_UNKNOWN', `unknown event ${JSON.stringify(event)}`);
    validateFunction(listener, 'listener');
    let wrapper = (change: ConfigChange) => { if (filter(change)) listener(change); };
    let list = wrappers.get(listener) ?? [];
    list.push(wrapper);
    wrappers.set(listener, list);
    system.on(EVENT as any, wrapper as any);
    return self;
}

function unlisten<T>(event: string, listener: (change: ConfigChange) => void, self: T): T {
    if (event !== 'change') throw new ConfigError('ERR_CONFIG_UNKNOWN', `unknown event ${JSON.stringify(event)}`);
    validateFunction(listener, 'listener');
    let list = wrappers.get(listener);
    let wrapper = list?.pop();
    if (wrapper !== undefined) system.off(EVENT as any, wrapper as any);
    return self;
}

/**
 * Define (or redefine) the configuration `name` and get its handle. Programs run fresh on every start, so a
 * redefinition replaces the earlier schema; stored values stay.
 */
export function define(name: string, schema: ConfigSchema): Config {
    validateString(name, 'name');
    if (!NAME_RE.test(name)) throw new ConfigError('ERR_CONFIG_INVALID', `${name}: invalid configuration name`);
    checkSchema(name, schema);
    let config = new Config(name, schema);
    defined.set(name, config);
    return config;
}

/** The handle of a defined configuration, or `undefined`. */
export function getConfig(name: string): Config | undefined {
    return defined.get(name);
}

/** The names of the defined configurations, sorted. */
export function names(): string[] {
    return [...defined.keys()].sort();
}

function split(path: string): [Config, string] {
    validateString(path, 'path');
    let dot = path.indexOf('.');
    let config = dot < 0 ? undefined : defined.get(path.slice(0, dot));
    if (config === undefined || dot < 0) {
        throw new ConfigError('ERR_CONFIG_UNKNOWN', `${path}: unknown key`);
    }
    return [config, path.slice(dot + 1)];
}

/** The value of `<name>.<key>`. */
export function get(path: string): any {
    let [config, key] = split(path);
    return config.get(key);
}

/** Set `<name>.<key>` (validated, persisted). */
export function set(path: string, value: unknown): void {
    let [config, key] = split(path);
    config.set(key, value);
}

/** Reset `<name>.<key>` to its default. */
export function unset(path: string): void {
    let [config, key] = split(path);
    config.unset(key);
}

/** The option of `<name>.<key>`. */
export function option(path: string): ConfigOption {
    let [config, key] = split(path);
    return config.schema[key] ?? (() => { throw new ConfigError('ERR_CONFIG_UNKNOWN', `${path}: unknown key`); })();
}

/** Every defined key whose path starts with `prefix`, with its value, default and whether it was set. */
export function list(prefix = ''): ConfigEntry[] {
    validateString(prefix, 'prefix');
    let out: ConfigEntry[] = [];
    for (let name of names()) {
        let config = defined.get(name)!;
        for (let key of config.keys()) {
            let path = `${name}.${key}`;
            if (!path.startsWith(prefix)) continue;
            let opt = config.schema[key]!;
            out.push({
                path, name, key, type: opt.type, value: config.get(key), default: clone(opt.default),
                isSet: config.has(key), description: opt.description ?? '',
            });
        }
    }
    return out;
}

/**
 * Read `text` as a value of `<name>.<key>`'s type (what the `config` program does with its argument): strings
 * as they are, numbers, booleans (`true`/`false`/`yes`/`no`/`on`/`off`/`1`/`0`), everything else as JSON.
 */
export function parse(path: string, text: string): unknown {
    let opt = option(path);
    switch (opt.type) {
        case 'string':
            return text;
        case 'number': {
            let n = text.trim() === '' ? NaN : Number(text);
            if (Number.isNaN(n)) throw new ConfigError('ERR_CONFIG_INVALID', `${path}: expected a number, got ${JSON.stringify(text)}`);
            return n;
        }
        case 'boolean': {
            let lower = text.toLowerCase();
            if (['true', 'yes', 'on', '1'].includes(lower)) return true;
            if (['false', 'no', 'off', '0'].includes(lower)) return false;
            throw new ConfigError('ERR_CONFIG_INVALID', `${path}: expected a boolean, got ${JSON.stringify(text)}`);
        }
        default:
            try { return JSON.parse(text); }
            catch { throw new ConfigError('ERR_CONFIG_INVALID', `${path}: expected JSON, got ${JSON.stringify(text)}`); }
    }
}

/** Listen to changes of any configuration (`system.on('config_change')`, restricted to this thread's lifetime). */
export function on(event: 'change', listener: (change: ConfigChange) => void): void {
    listen(event, listener, () => true, undefined);
}

export function once(event: 'change', listener: (change: ConfigChange) => void): void {
    validateFunction(listener, 'listener');
    let wrapper = (change: ConfigChange) => {
        system.off(EVENT as any, wrapper as any);
        listener(change);
    };
    system.on(EVENT as any, wrapper as any);
}

export function off(event: 'change', listener: (change: ConfigChange) => void): void {
    unlisten(event, listener, undefined);
}

// The exports implement the module's public type (types/config.d.ts).
type Exports<T extends ConfigModule> = T;
type _Exports = Exports<typeof import('/rom/lib/config')>;
