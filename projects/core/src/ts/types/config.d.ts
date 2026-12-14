// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `config` — per-program configuration (ROM module /rom/lib/config): a program defines the keys it understands once
// (type, default, validation) and its values are stored in `/etc/<name>.json`. The `config` program lists, reads and
// sets them as `<name>.<key>`.

/** One configuration key. */
interface ConfigOption {
    /** The JSON type of the value (`'any'` leaves checking to `enum` / `validate`). */
    type: 'string' | 'number' | 'boolean' | 'array' | 'object' | 'any';
    /** Used while the key has no valid stored value; must itself be valid. */
    default: unknown;
    /** What the key does (shown by `config list`). */
    description?: string;
    /** `'number'`: the value must be an integer. */
    integer?: boolean;
    /** `'number'`: the smallest allowed value. */
    min?: number;
    /** `'number'`: the largest allowed value. */
    max?: number;
    /** The only allowed values (compared as JSON). */
    enum?: readonly unknown[];
    /** `'array'`: the type every item must have. */
    items?: 'string' | 'number' | 'boolean';
    /** `'object'`: the type every property value must have. */
    values?: 'string' | 'number' | 'boolean';
    /** A further check: return a message to reject the value. */
    validate?(value: unknown): string | void;
}

/** The keys of one configuration. */
type ConfigSchema = Record<string, ConfigOption>;

/** The type of a key's value, from its option (`define` infers it from the schema). */
type ConfigValue<O extends ConfigOption> =
    O['type'] extends 'string' ? string :
    O['type'] extends 'number' ? number :
    O['type'] extends 'boolean' ? boolean :
    O['type'] extends 'array' ? (O['items'] extends 'string' ? string[] : O['items'] extends 'number' ? number[]
        : O['items'] extends 'boolean' ? boolean[] : unknown[]) :
    O['type'] extends 'object' ? (O['values'] extends 'string' ? Record<string, string>
        : O['values'] extends 'number' ? Record<string, number> : O['values'] extends 'boolean' ? Record<string, boolean>
        : Record<string, unknown>) :
    any;

/** What the `config_change` event and `on('change')` listeners get. */
interface ConfigChange {
    /** The configuration, e.g. `'gps'`. */
    readonly name: string;
    /** The key within it, e.g. `'timeout'`. */
    readonly key: string;
    /** `<name>.<key>`. */
    readonly path: string;
    /** The effective value now (the default after an `unset`). */
    readonly value: any;
    /** The effective value before. */
    readonly oldValue: any;
}

/** A key as `list` reports it. */
interface ConfigEntry {
    readonly path: string;
    readonly name: string;
    readonly key: string;
    readonly type: ConfigOption['type'];
    /** The effective value. */
    readonly value: any;
    readonly default: any;
    /** Whether a value is stored (otherwise the default applies). */
    readonly isSet: boolean;
    readonly description: string;
}

/** Thrown for unknown keys (`ERR_CONFIG_UNKNOWN`) and values that are not valid (`ERR_CONFIG_INVALID`). */
interface ConfigError extends Error {
    readonly code: 'ERR_CONFIG_UNKNOWN' | 'ERR_CONFIG_INVALID';
}

/** The handle of one defined configuration. */
interface Config<S extends ConfigSchema = ConfigSchema> {
    readonly name: string;
    /** The (frozen) schema. */
    readonly schema: Readonly<S>;
    /** The stored value if it is still valid, else the default. Objects and arrays are copies. */
    get<K extends keyof S & string>(key: K): ConfigValue<S[K]>;
    /** Whether `key` has a stored value of its own. */
    has(key: keyof S & string): boolean;
    /**
     * Validate and store `value`; a change is announced when the effective value differs. Throws if the file
     * `/etc/<name>.json` exists but is not a JSON object (it is not overwritten).
     */
    set<K extends keyof S & string>(key: K, value: ConfigValue<S[K]>): void;
    /** Drop the stored value, so the default applies again. */
    unset(key: keyof S & string): void;
    keys(): Array<keyof S & string>;
    /** Every key with its effective value. */
    all(): { [K in keyof S & string]: ConfigValue<S[K]> };
    /**
     * Listen to changes of this configuration, made by any program on the computer. Like `system.on`, the listener
     * belongs to the calling thread and goes away with it; it is called on a later turn of that thread's loop (so it
     * may block), also for a change made by the same thread.
     */
    on(event: 'change', listener: (change: ConfigChange) => void): this;
    once(event: 'change', listener: (change: ConfigChange) => void): this;
    off(event: 'change', listener: (change: ConfigChange) => void): this;
}

interface ConfigModule {
    /** The directory the files live in (`/etc`). */
    readonly ETC: string;
    readonly Config: new <S extends ConfigSchema>(name: string, schema: S) => Config<S>;
    readonly ConfigError: new (code: ConfigError['code'], message: string) => ConfigError;
    /**
     * Define the configuration `name` (a file `/etc/<name>.json`); throws if a default is invalid. Defining the same
     * schema again returns the same handle, a different schema for a defined name is an error.
     */
    define<const S extends ConfigSchema>(name: string, schema: S): Config<S>;
    /** The handle of a defined configuration. */
    getConfig(name: string): Config | undefined;
    /** The defined configurations, sorted. */
    names(): string[];
    /** The value of `<name>.<key>`. */
    get(path: string): any;
    /** Set `<name>.<key>`. */
    set(path: string, value: unknown): void;
    /** Reset `<name>.<key>` to its default. */
    unset(path: string): void;
    /** The option of `<name>.<key>`. */
    option(path: string): ConfigOption;
    /** Every defined key whose path starts with `prefix`. */
    list(prefix?: string): ConfigEntry[];
    /** Read text as a value of the key's type (strings as is, numbers, booleans, otherwise JSON). */
    parse(path: string, text: string): unknown;
    /** The stored value of `<name>.<key>` as on disk, defined or not (`undefined`: none). */
    rawGet(path: string): unknown;
    /** The keys stored for the configuration `name` as on disk, defined or not. */
    rawKeys(name: string): string[];
    /** Store a JSON value without a schema (checked when the program defines the key). */
    rawSet(path: string, value: unknown): void;
    /** Remove a stored value without a schema. */
    rawUnset(path: string): void;
    /** Listen to changes of every configuration. */
    on(event: 'change', listener: (change: ConfigChange) => void): void;
    once(event: 'change', listener: (change: ConfigChange) => void): void;
    off(event: 'change', listener: (change: ConfigChange) => void): void;
}

interface CustomEventMap {
    /** A configuration value changed (emitted by `config`; the same as `config.on('change')`). */
    config_change: [change: ConfigChange];
}

/**
 * `internal/config` (Java's `ConfigAPI`): the checks of `config`, shared by every language's wrapper. Options and
 * values are JSON text (the value model has no null and no empty list); failures are `ERR_CONFIG_INVALID`.
 */
interface NativeConfigAPI {
    checkName(name: string): void;
    checkKey(path: string, key: string): void;
    /** A known type, and a default that fits (the option's own `validate` is the wrapper's). */
    checkOption(path: string, option: string): void;
    /** Why the value (undefined: none) does not fit the option, or undefined. */
    problem(option: string, value?: string): string | undefined;
    /** The text as a value of the type, as JSON (what the `config` program does with its argument). */
    parse(path: string, type: ConfigOption["type"], text: string): string;
}

/** Meant for ROM library code (`/rom/lib`). */
declare module "internal/config" { const config: NativeConfigAPI; export = config; }

declare function require(id: "config"): ConfigModule;
declare module "config" { const config: ConfigModule; export = config; }
