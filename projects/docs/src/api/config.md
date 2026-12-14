---
module: config
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# config

Typed settings of programs, stored in `/etc/<name>.json`. A program defines the keys it understands once, with a type,
a default and a description; its values are then read, set and checked against that definition, and the `config`
program lists and changes them as `<name>.<key>`.

A key's type is a boolean, a number (optionally an integer, with a smallest and a largest value), text, a list (of one
type), an object (with values of one type) or anything. It may also allow only some values, or check a value with a
function of its own. A value that is no longer valid reads as the default. Every change is announced on the `system`
bus as `config_change`, with the configuration, the key, the value and the old value.

Both languages keep the same files and hear each other's changes. In Lua the handles' methods take a colon, a handle
without registering it is `config.Config.new(name, schema)`, keys come sorted (a table has no order), and an empty
table is an empty list where the type is a list.

## ETC {#ETC}

The directory the configurations are stored in: `/etc`.

## Config {#Config}

One defined configuration: its keys, read and changed by name.

## Config.name {#Config.name}

The configuration's name, also the name of its file.

## Config.schema {#Config.schema}

The definition of the configuration's keys, which cannot be changed.

## Config.get {#Config.get}

The value of a key: the stored value while it is valid, else the default. Lists and objects are copies.

## Config.has {#Config.has}

Whether a key has a stored value of its own.

## Config.set {#Config.set}

Checks a value against the key's definition and stores it; a change is announced when the value in effect differs.
Fails with `ERR_CONFIG_INVALID` for a value that is not valid, and when the file exists but holds no JSON object (it is
not overwritten).

## Config.unset {#Config.unset}

Removes the stored value of a key, so its default applies again.

## Config.keys {#Config.keys}

The names of the configuration's keys.

## Config.all {#Config.all}

Every key with the value in effect.

## Config.on {#Config.on}

Calls a function on every change of the configuration, by any program of the computer, with the change. The function
belongs to the program that added it and runs a moment later, also for a change the program made itself.

## Config.once {#Config.once}

Like `on`, but only for the next change.

## Config.off {#Config.off}

Stops calling a function that `on` or `once` added.

## ConfigError {#ConfigError}

The error for an unknown key (`ERR_CONFIG_UNKNOWN`) and a value that is not valid (`ERR_CONFIG_INVALID`).

## ConfigError.code {#ConfigError.code}

What went wrong: `ERR_CONFIG_UNKNOWN` or `ERR_CONFIG_INVALID`.

## define {#define}

Defines a configuration by name and gives it. Fails when a default is not valid. Defining the same keys again gives
the same configuration; different keys for a name already defined are an error.

## getConfig {#getConfig}

A configuration that was defined, by name, or nothing.

## names {#names}

The names of the defined configurations, sorted.

## get {#get}

The value of a key given as `<name>.<key>`.

## set {#set}

Sets a key given as `<name>.<key>`, as `Config.set` does.

## unset {#unset}

Gives a key given as `<name>.<key>` its default back.

## option {#option}

The definition of a key given as `<name>.<key>`.

## list {#list}

Every defined key whose `<name>.<key>` starts with a prefix (all of them by default): its path, type, value in effect,
default, whether it is set and its description.

## parse {#parse}

Reads text as a value of a key's type: text as it is, numbers, true and false, anything else as JSON.

## rawGet {#rawGet}

The stored value of `<name>.<key>` as it is on disk, whether the key is defined or not; nothing when none is stored.

## rawKeys {#rawKeys}

The keys stored on disk for a configuration, defined or not.

## rawSet {#rawSet}

Stores a JSON value without checking it against a definition; it is checked once a program defines the key.

## rawUnset {#rawUnset}

Removes a stored value without a definition.

## on {#on}

Calls a function on every change of every configuration.

## once {#once}

Like `on`, but only for the next change.

## off {#off}

Stops calling a function that `on` or `once` added.

## ConfigChange {#ConfigChange}

A change of a configuration value, as the change event reports it.

- `name` (string): the configuration, such as `gps`.
- `key` (string): the key within it, such as `timeout`.
- `path` (string): both together, `<name>.<key>`.
- `value` (any): the value that applies now: the default after the value was removed.
- `oldValue` (any): the value that applied before.

## ConfigEntry {#ConfigEntry}

A key of a configuration, as `list` reports it.

- `path` (string): `<name>.<key>`.
- `name` (string): the configuration.
- `key` (string): the key within it.
- `type` (string): the type of its values: `string`, `number`, `boolean`, `array`, `object` or `any`.
- `value` (any): the value that applies: the stored one, else the default.
- `default` (any): the default.
- `isSet` (boolean): whether a value is stored; if not, the default applies.
- `description` (string): what the key is for.

## ConfigOption {#ConfigOption}

One key of a configuration, as `define` takes it: the type of its values, its default and what it is for, and the rules
a value must follow.

## ConfigOption.type {#ConfigOption.type}

The type of the values: `string`, `number`, `boolean`, `array`, `object`, or `any`, which leaves the checking to `enum`
and `validate`.

## ConfigOption.default {#ConfigOption.default}

The value while the key has no valid stored value; it must follow the rules itself.

## ConfigOption.description {#ConfigOption.description}

What the key does, as `config list` shows it.

## ConfigOption.integer {#ConfigOption.integer}

For a number: it must be a whole number.

## ConfigOption.min {#ConfigOption.min}

For a number: the smallest allowed value.

## ConfigOption.max {#ConfigOption.max}

For a number: the largest allowed value.

## ConfigOption.enum {#ConfigOption.enum}

The only allowed values, compared as JSON.

## ConfigOption.items {#ConfigOption.items}

For a list: the type every item must have.

## ConfigOption.values {#ConfigOption.values}

For an object: the type every value in it must have.

## ConfigOption.validate {#ConfigOption.validate}

A further check of a value: it gives a message to reject the value, or nothing to accept it.
