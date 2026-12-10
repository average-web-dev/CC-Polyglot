// SPDX-FileCopyrightText: 2026 average-web-dev
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/config.ts — per-program configuration in /etc/<name>.json (M4, #69).
//
// A program or module defines its schema once (`config.define('gps', { timeout: { type: 'number', default: 2 } })`)
// and reads and writes its values through the returned `Config`; the `config` program addresses a value as
// `<name>.<key>`. Only values that were set are stored (defaults live in the schema), the file is read on every
// access so edits by hand count, and a change is announced on the computer's event bus as `config_change`
// (`system.emit`), so listeners of any program on the same computer hear it and go away with their thread.

import storage from 'storage';
import system from 'system';
import { validateFunction, validateObject, validateString } from '/rom/lang/js/lib/internal/validators';
import { Dir } from '/rom/lang/js/lib/internal/constants';

export const ETC = Dir.ETC;

const NAME_RE = /^[A-Za-z][A-Za-z0-9_-]*$/;
const KEY_RE = /^[A-Za-z_][A-Za-z0-9_-]*$/;
const EVENT = 'config_change';
const TYPES = ['string', 'number', 'boolean', 'array', 'object', 'any'];

export class ConfigError extends Error {
    readonly code: 'ERR_CONFIG_UNKNOWN' | 'ERR_CONFIG_INVALID';

    constructor(code: ConfigError['code'], message: string) {
        super(message);
        this.name = 'ConfigError';
        this.code = code;
    }
}

const defined = new Map<string, Config<any>>();

function owns(object: object, key: string): boolean {
    return Object.prototype.hasOwnProperty.call(object, key);
}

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

function checkName(name: unknown): asserts name is string {
    validateString(name, 'name');
    if (!NAME_RE.test(name)) throw new ConfigError('ERR_CONFIG_INVALID', `${name}: invalid configuration name`);
}

function checkKey(path: string, key: string): void {
    if (!KEY_RE.test(key) || key === '__proto__') throw new ConfigError('ERR_CONFIG_INVALID', `${path}: invalid key name`);
}

/** The problem with `value` as a `kind` (`'string'`, `'number'`, `'boolean'`), or `null`. */
function checkKind(value: unknown, kind: string): string | null {
    return typeof value === kind ? null : `expected a ${kind}, got ${typeName(value)}`;
}

/** Why `value` does not fit `option`, or `null` if it does. */
function problem(option: ConfigOption, value: unknown): string | null {
    if (value === undefined) return 'must not be undefined';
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

/** A frozen copy of the schema, so that nobody can loosen an option after it was checked. */
function freezeSchema(name: string, schema: ConfigSchema): ConfigSchema {
    validateObject(schema, 'schema');
    let copy: Record<string, ConfigOption> = {};
    for (let key of Object.keys(schema)) {
        checkKey(`${name}.${key}`, key);
        let option = schema[key]!;
        if (!isPlainObject(option) || !TYPES.includes((option as ConfigOption).type)) {
            throw new ConfigError('ERR_CONFIG_INVALID', `${name}.${key}: unknown type ${JSON.stringify((option as any)?.type)}`);
        }
        let frozen: ConfigOption = Object.freeze({
            ...option,
            default: clone(option.default),
            ...(option.enum === undefined ? {} : { enum: Object.freeze(clone([...option.enum])) }),
        });
        let bad = problem(frozen, frozen.default);
        if (bad !== null) throw new ConfigError('ERR_CONFIG_INVALID', `${name}.${key}: invalid default: ${bad}`);
        copy[key] = frozen;
    }
    return Object.freeze(copy);
}

function fileOf(name: string): string {
    return `${ETC}/${name}.json`;
}

function storeOf(name: string): StoredValue<unknown> {
    return storage.open(fileOf(name), { indent: 2 });
}

function invalidFile(name: string): ConfigError {
    return new ConfigError('ERR_CONFIG_INVALID', `${fileOf(name)}: invalid JSON`);
}

/**
 * The stored values of `name`. A missing file is empty. A file that is not a JSON object is empty too, unless `strict`
 * (before a write): then it is an error, so that a hand-broken file is not overwritten and its other keys lost.
 */
function readStored(name: string, strict: boolean): Record<string, unknown> {
    let value: unknown;
    try {
        value = storeOf(name).get();
    } catch (error: any) {
        if (error?.code !== 'ERR_STORAGE_INVALID') throw error;
        if (strict) throw invalidFile(name);
        return {};
    }
    if (value === undefined) return {};
    if (isPlainObject(value)) return value;
    if (strict) throw invalidFile(name);
    return {};
}

/**
 * Change the stored values of `name` under the file's lock (`storage`): written atomically, the file removed when
 * nothing is left in it. A file that is not a JSON object is an error, as in `readStored(name, true)`.
 */
function changeStored(name: string, change: (stored: Record<string, unknown>) => void): void {
    try {
        storeOf(name).update((value) => {
            if (value !== undefined && !isPlainObject(value)) throw invalidFile(name);
            let stored: Record<string, unknown> = value === undefined ? {} : { ...value };
            change(stored);
            return Object.keys(stored).length === 0 ? undefined : stored;
        });
    } catch (error: any) {
        if (error?.code === 'ERR_STORAGE_INVALID') throw invalidFile(name);
        throw error;
    }
}

function announce(name: string, key: string, oldValue: unknown, value: unknown): void {
    if (sameValue(value, oldValue)) return;
    system.emit(EVENT, { name, key, path: `${name}.${key}`, value, oldValue });
}

// ── listeners ──────────────────────────────────────────────────────────────────────────────────────────────────────

type Wrapper = (change: ConfigChange) => void;

// The bus listener behind each (owner, user listener) pair, so that off() removes exactly what that owner added.
const wrappers = new WeakMap<object, Map<Function, Wrapper[]>>();
const MODULE_OWNER = {};

/**
 * A change announced by a program that does not know the schema (another process on GraalJS: `config set` of a key it
 * did not define) has no value for "not set": fill in this program's default.
 */
function withDefaults(change: ConfigChange): ConfigChange {
    let config = defined.get(change.name);
    let option = config === undefined || !owns(config.schema, change.key) ? undefined : config.schema[change.key];
    if (option === undefined || (change.oldValue !== undefined && change.value !== undefined)) return change;
    return {
        ...change,
        oldValue: change.oldValue === undefined ? clone(option.default) : change.oldValue,
        value: change.value === undefined ? clone(option.default) : change.value,
    };
}

function checkEvent(event: string): void {
    if (event !== 'change') throw new ConfigError('ERR_CONFIG_UNKNOWN', `unknown event ${JSON.stringify(event)}`);
}

function addListener(owner: object, event: string, listener: (change: ConfigChange) => void,
                     filter: (change: ConfigChange) => boolean, once: boolean): void {
    checkEvent(event);
    validateFunction(listener, 'listener');
    // Emitted synchronously, this runs as a listener of a foreign thread, which may not block or throw into the
    // emitter; the immediate puts the call into the listener's own thread.
    let wrapper: Wrapper = (change) => {
        change = withDefaults(change);
        if (!filter(change)) return;
        if (once) removeListener(owner, event, listener, wrapper);
        setImmediate(() => listener(change));
    };
    let byListener = wrappers.get(owner) ?? new Map<Function, Wrapper[]>();
    wrappers.set(owner, byListener);
    byListener.set(listener, [...(byListener.get(listener) ?? []), wrapper]);
    system.on(EVENT, wrapper);
}

function removeListener(owner: object, event: string, listener: (change: ConfigChange) => void, only?: Wrapper): void {
    checkEvent(event);
    validateFunction(listener, 'listener');
    let list = wrappers.get(owner)?.get(listener);
    if (list === undefined || list.length === 0) return;
    let wrapper = only ?? list[list.length - 1]!;
    let rest = list.filter((w) => w !== wrapper);
    if (rest.length === 0) wrappers.get(owner)!.delete(listener);
    else wrappers.get(owner)!.set(listener, rest);
    system.off(EVENT, wrapper);
}

// ── Config ─────────────────────────────────────────────────────────────────────────────────────────────────────────

export class Config<S extends ConfigSchema = ConfigSchema> {
    readonly name: string;
    readonly schema: Readonly<S>;

    constructor(name: string, schema: S) {
        checkName(name);
        this.name = name;
        this.schema = freezeSchema(name, schema) as Readonly<S>;
    }

    #option(key: string): ConfigOption {
        validateString(key, 'key');
        if (!owns(this.schema, key)) throw new ConfigError('ERR_CONFIG_UNKNOWN', `${this.name}.${key}: unknown key`);
        return this.schema[key]!;
    }

    /** The value of `key`: the stored one if it is still valid, else the default. */
    get<K extends keyof S & string>(key: K): ConfigValue<S[K]> {
        let option = this.#option(key);
        let stored = readStored(this.name, false);
        if (owns(stored, key) && problem(option, stored[key]) === null) return clone(stored[key]) as ConfigValue<S[K]>;
        return clone(option.default) as ConfigValue<S[K]>;
    }

    /** Whether `key` has a stored (valid) value of its own. */
    has(key: keyof S & string): boolean {
        let option = this.#option(key);
        let stored = readStored(this.name, false);
        return owns(stored, key) && problem(option, stored[key]) === null;
    }

    /** Store `value` for `key` after validating it; emits a change if the effective value changed. */
    set<K extends keyof S & string>(key: K, value: ConfigValue<S[K]>): void {
        let option = this.#option(key);
        let bad = problem(option, value);
        if (bad !== null) throw new ConfigError('ERR_CONFIG_INVALID', `${this.name}.${key}: ${bad}`);
        let oldValue: unknown;
        changeStored(this.name, (stored) => {
            oldValue = this.get(key);
            stored[key] = clone(value);
        });
        announce(this.name, key, oldValue, this.get(key));
    }

    /** Forget the stored value of `key`, so the default applies again. */
    unset(key: keyof S & string): void {
        this.#option(key);
        if (!owns(readStored(this.name, true), key)) return;
        let oldValue: unknown;
        changeStored(this.name, (stored) => {
            oldValue = this.get(key);
            delete stored[key];
        });
        announce(this.name, key, oldValue, this.get(key));
    }

    /** The keys of the schema. */
    keys(): Array<keyof S & string> {
        return Object.keys(this.schema) as Array<keyof S & string>;
    }

    /** Every key with its effective value. */
    all(): { [K in keyof S & string]: ConfigValue<S[K]> } {
        let out: Record<string, unknown> = {};
        for (let key of this.keys()) out[key] = this.get(key);
        return out as { [K in keyof S & string]: ConfigValue<S[K]> };
    }

    on(event: 'change', listener: (change: ConfigChange) => void): this {
        addListener(this, event, listener, (change) => change.name === this.name, false);
        return this;
    }

    once(event: 'change', listener: (change: ConfigChange) => void): this {
        addListener(this, event, listener, (change) => change.name === this.name, true);
        return this;
    }

    off(event: 'change', listener: (change: ConfigChange) => void): this {
        removeListener(this, event, listener);
        return this;
    }
}

function fingerprint(schema: ConfigSchema): string {
    return JSON.stringify(schema, (_key, value) => (typeof value === 'function' ? String(value) : value));
}

/**
 * Define the configuration `name` and get its handle. Programs run fresh on every start, so defining the same
 * schema again returns the existing handle; a different schema for a defined name is an error (a program cannot take
 * over the keys of another). Stored values stay.
 */
export function define<const S extends ConfigSchema>(name: string, schema: S): Config<S> {
    let config = new Config(name, schema);
    let existing = defined.get(name);
    if (existing !== undefined) {
        if (fingerprint(existing.schema) !== fingerprint(config.schema)) {
            throw new ConfigError('ERR_CONFIG_INVALID', `${name}: already defined with a different schema`);
        }
        return existing as Config<S>;
    }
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
    if (config === undefined) throw new ConfigError('ERR_CONFIG_UNKNOWN', `${path}: unknown key`);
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
    if (!owns(config.schema, key)) throw new ConfigError('ERR_CONFIG_UNKNOWN', `${path}: unknown key`);
    return config.schema[key]!;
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

// ── values without a schema ────────────────────────────────────────────────────────────────────────────────────────

function splitRaw(path: string): [string, string] {
    validateString(path, 'path');
    let dot = path.indexOf('.');
    if (dot < 0) throw new ConfigError('ERR_CONFIG_INVALID', `${path}: expected <name>.<key>`);
    let name = path.slice(0, dot), key = path.slice(dot + 1);
    checkName(name);
    checkKey(path, key);
    return [name, key];
}

/** The stored value of `<name>.<key>` as it is on disk, whether or not the name is defined (`undefined`: none). */
export function rawGet(path: string): unknown {
    let [name, key] = splitRaw(path);
    let stored = readStored(name, false);
    return owns(stored, key) ? clone(stored[key]) : undefined;
}

/** The keys stored for the configuration `name` as on disk, defined or not (in the file's order). */
export function rawKeys(name: string): string[] {
    checkName(name);
    return Object.keys(readStored(name, false));
}

/**
 * Store a JSON `value` for `<name>.<key>` without a schema (a program that has not run yet in this boot): it is
 * checked when the program defines the key, and ignored while it does not fit.
 */
export function rawSet(path: string, value: unknown): void {
    let [name, key] = splitRaw(path);
    if (value === undefined) throw new ConfigError('ERR_CONFIG_INVALID', `${path}: must not be undefined`);
    let oldValue: unknown;
    changeStored(name, (stored) => {
        oldValue = owns(stored, key) ? stored[key] : undefined;
        stored[key] = clone(value);
    });
    announce(name, key, oldValue, value);
}

/** Remove the stored value of `<name>.<key>` without a schema. */
export function rawUnset(path: string): void {
    let [name, key] = splitRaw(path);
    if (!owns(readStored(name, true), key)) return;
    let oldValue: unknown;
    changeStored(name, (stored) => {
        oldValue = stored[key];
        delete stored[key];
    });
    announce(name, key, oldValue, undefined);
}

/** Listen to changes of every configuration (like `system.on`, the listener belongs to the calling thread). */
export function on(event: 'change', listener: (change: ConfigChange) => void): void {
    addListener(MODULE_OWNER, event, listener, () => true, false);
}

export function once(event: 'change', listener: (change: ConfigChange) => void): void {
    addListener(MODULE_OWNER, event, listener, () => true, true);
}

export function off(event: 'change', listener: (change: ConfigChange) => void): void {
    removeListener(MODULE_OWNER, event, listener);
}

// The exports implement the module's public type (types/config.d.ts).
type Exports<T extends ConfigModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/config')>;
