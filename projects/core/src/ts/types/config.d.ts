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
interface Config {
    readonly name: string;
    readonly schema: Readonly<ConfigSchema>;
    /** The stored value if it is still valid, else the default. Objects and arrays are copies. */
    get(key: string): any;
    /** Whether `key` has a stored value of its own. */
    has(key: string): boolean;
    /** Validate and store `value`; a change is announced when the effective value differs. */
    set(key: string, value: unknown): void;
    /** Drop the stored value, so the default applies again. */
    unset(key: string): void;
    keys(): string[];
    /** Every key with its effective value. */
    all(): Record<string, any>;
    /**
     * Listen to changes of this configuration, made by any program on the computer. Like `system.on`, the listener
     * belongs to the calling thread.
     */
    on(event: 'change', listener: (change: ConfigChange) => void): this;
    once(event: 'change', listener: (change: ConfigChange) => void): this;
    off(event: 'change', listener: (change: ConfigChange) => void): this;
}

interface ConfigModule {
    /** The directory the files live in (`/etc`). */
    readonly ETC: string;
    readonly Config: new (name: string, schema: ConfigSchema) => Config;
    readonly ConfigError: new (code: ConfigError['code'], message: string) => ConfigError;
    /** Define (or redefine) the configuration `name` (a file `/etc/<name>.json`); throws if a default is invalid. */
    define(name: string, schema: ConfigSchema): Config;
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
    /** Listen to changes of every configuration. */
    on(event: 'change', listener: (change: ConfigChange) => void): void;
    once(event: 'change', listener: (change: ConfigChange) => void): void;
    off(event: 'change', listener: (change: ConfigChange) => void): void;
}

interface CustomEventMap {
    /** A configuration value changed (emitted by `config`; the same as `config.on('change')`). */
    config_change: [change: ConfigChange];
}

declare function require(id: "config"): ConfigModule;
declare module "config" { const config: ConfigModule; export = config; }
