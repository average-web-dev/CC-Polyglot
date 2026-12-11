---
module: config
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# config

<!-- seed -->
Typed settings in `/etc/<name>.json`: `import config from 'config'`.

Types: `boolean`, `number` (`integer`, `min`, `max`), `string` (`enum`), `array`, `object`, `any`. `get`, `set`, `unset`,
`list(prefix)` work on `name.key` paths too. A change emits `config_change` on the `system` bus.

## ETC {#ETC}

<!-- seed -->
The directory the files live in (`/etc`).

## Config {#Config}

<!-- seed -->


## Config.name {#Config.name}

<!-- seed -->


## Config.schema {#Config.schema}

<!-- seed -->
The (frozen) schema.

## Config.get {#Config.get}

<!-- seed -->
The stored value if it is still valid, else the default. Objects and arrays are copies.

## Config.has {#Config.has}

<!-- seed -->
Whether `key` has a stored value of its own.

## Config.set {#Config.set}

<!-- seed -->
Validate and store `value`; a change is announced when the effective value differs. Throws if the file
`/etc/<name>.json` exists but is not a JSON object (it is not overwritten).

## Config.unset {#Config.unset}

<!-- seed -->
Drop the stored value, so the default applies again.

## Config.keys {#Config.keys}

<!-- seed -->


## Config.all {#Config.all}

<!-- seed -->
Every key with its effective value.

## Config.on {#Config.on}

<!-- seed -->
Listen to changes of this configuration, made by any program on the computer. Like `system.on`, the listener
belongs to the calling thread and goes away with it; it is called on a later turn of that thread's loop (so it
may block), also for a change made by the same thread.

## Config.once {#Config.once}

<!-- seed -->


## Config.off {#Config.off}

<!-- seed -->


## ConfigError {#ConfigError}

<!-- seed -->


## ConfigError.code {#ConfigError.code}

<!-- seed -->


## define {#define}

<!-- seed -->
Define the configuration `name` (a file `/etc/<name>.json`); throws if a default is invalid. Defining the same
schema again returns the same handle, a different schema for a defined name is an error.

## getConfig {#getConfig}

<!-- seed -->
The handle of a defined configuration.

## names {#names}

<!-- seed -->
The defined configurations, sorted.

## get {#get}

<!-- seed -->
The value of `<name>.<key>`.

## set {#set}

<!-- seed -->
Set `<name>.<key>`.

## unset {#unset}

<!-- seed -->
Reset `<name>.<key>` to its default.

## option {#option}

<!-- seed -->
The option of `<name>.<key>`.

## list {#list}

<!-- seed -->
Every defined key whose path starts with `prefix`.

## parse {#parse}

<!-- seed -->
Read text as a value of the key's type (strings as is, numbers, booleans, otherwise JSON).

## rawGet {#rawGet}

<!-- seed -->
The stored value of `<name>.<key>` as on disk, defined or not (`undefined`: none).

## rawKeys {#rawKeys}

<!-- seed -->
The keys stored for the configuration `name` as on disk, defined or not.

## rawSet {#rawSet}

<!-- seed -->
Store a JSON value without a schema (checked when the program defines the key).

## rawUnset {#rawUnset}

<!-- seed -->
Remove a stored value without a schema.

## on {#on}

<!-- seed -->
Listen to changes of every configuration.

## once {#once}

<!-- seed -->


## off {#off}

<!-- seed -->

