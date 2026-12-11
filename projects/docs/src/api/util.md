---
module: util
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# util

<!-- seed -->
Node's `util` module: `import util from 'util'`.

- `format(fmt, ...args)`, `inspect(value, options?)`, `isDeepStrictEqual(a, b)`, `styleText(style, text)`.
- `promisify(fn)`, `callbackify(fn)`, `deprecate(fn, message, code?)`, `debuglog(section)` (`NODE_DEBUG`).
- `types` (`isPromise`, `isDate`, `isRegExp`, …), `parseEnv(text)`, `getSystemErrorName(errno)`, `aborted(signal)`.
- `TextEncoder`, `TextDecoder`, `MIMEType`, `stripVTControlCharacters(text)`, `inherits`.

### Command lines

`parseArgs({ args, options, allowPositionals })` is Node's parser. `defineCommand(definition)` describes a program's
command line once: options, positionals, subcommands and examples. Its `parse(argv)` returns typed arguments, prints
`--help` and reports mistakes (`prog: message`, exit code 2). A program that exports it as `command` gets Tab
completion, `--help` and its man page from it:

Option types: `boolean` (the default), `string`, `number`, `integer` (with `min` / `max`), or `choices`. Positionals
may be `required` or `variadic` (the last one). `complete` is `'file'`, `'directory'`, `'program'`, `'device'` or a
function `(partial, context) => string[]`.

## format {#format}

<!-- seed -->
printf-like formatting: `%s %d %i %f %j %o %O %c %%`; extra arguments are appended (inspected unless strings).

## formatWithOptions {#formatWithOptions}

<!-- seed -->


## inspect {#inspect}

<!-- seed -->
A string representation of any value, for debugging (circular references, depth limit, line breaking).

## inherits {#inherits}

<!-- seed -->
Make `constructor.prototype` inherit from `superConstructor.prototype` (legacy).

## promisify {#promisify}

<!-- seed -->
Turn a function taking an error-first callback as its last argument into one returning a Promise.

## stripVTControlCharacters {#stripVTControlCharacters}

<!-- seed -->
Remove ANSI escape sequences.

## styleText {#styleText}

<!-- seed -->
Wrap `text` in the ANSI codes of one or more styles, e.g. `styleText("red", "error")`.

## isDeepStrictEqual {#isDeepStrictEqual}

<!-- seed -->
Deep strict equality of two values.

## types {#types}

<!-- seed -->
Type checks by a value's built-in type (`isPromise`, `isDate`, `isUint8Array`, …).

## callbackify {#callbackify}

<!-- seed -->
The callback version of a function returning a promise: its last argument becomes `(err, value) => …`.

## deprecate {#deprecate}

<!-- seed -->
Wrap `fn` so that its first call prints a DeprecationWarning; with `code`, once for every function sharing it.

## debuglog {#debuglog}

<!-- seed -->
A logger writing `SECTION pid: message` to stderr while NODE_DEBUG names the section (`*` wildcards).

## debug {#debug}

<!-- seed -->
Alias of debuglog.

## parseEnv {#parseEnv}

<!-- seed -->
Parse the content of a `.env` file (`KEY=value`, `export`, comments, quotes).

## aborted {#aborted}

<!-- seed -->
A promise that resolves once `signal` aborts.

## getSystemErrorName {#getSystemErrorName}

<!-- seed -->
The name of a (negative) system error number: `-2` → `'ENOENT'`.

## getSystemErrorMessage {#getSystemErrorMessage}

<!-- seed -->
The message of a (negative) system error number: `-2` → `'no such file or directory'`.

## getSystemErrorMap {#getSystemErrorMap}

<!-- seed -->
Every known system error: errno → [name, message].

## toUSVString {#toUSVString}

<!-- seed -->
The string with lone surrogates replaced by U+FFFD.

## TextEncoder {#TextEncoder}

<!-- seed -->
The global TextEncoder / TextDecoder.

## TextEncoder.encoding {#TextEncoder.encoding}

<!-- seed -->


## TextEncoder.encode {#TextEncoder.encode}

<!-- seed -->


## TextEncoder.encodeInto {#TextEncoder.encodeInto}

<!-- seed -->
Encode as much of `source` as fits into `destination` (never half a character).

## TextDecoder {#TextDecoder}

<!-- seed -->


## TextDecoder.encoding {#TextDecoder.encoding}

<!-- seed -->


## TextDecoder.fatal {#TextDecoder.fatal}

<!-- seed -->


## TextDecoder.ignoreBOM {#TextDecoder.ignoreBOM}

<!-- seed -->


## TextDecoder.decode {#TextDecoder.decode}

<!-- seed -->


## MIMEType {#MIMEType}

<!-- seed -->
A MIME type (WHATWG): `type/subtype` and parameters.

## MIMEType.type {#MIMEType.type}

<!-- seed -->


## MIMEType.subtype {#MIMEType.subtype}

<!-- seed -->


## MIMEType.essence {#MIMEType.essence}

<!-- seed -->
`type/subtype`.

## MIMEType.params {#MIMEType.params}

<!-- seed -->


## MIMEType.toString {#MIMEType.toString}

<!-- seed -->


## MIMEType.toJSON {#MIMEType.toJSON}

<!-- seed -->


## MIMEParams {#MIMEParams}

<!-- seed -->


## MIMEParams.delete {#MIMEParams.delete}

<!-- seed -->


## MIMEParams.get {#MIMEParams.get}

<!-- seed -->


## MIMEParams.has {#MIMEParams.has}

<!-- seed -->


## MIMEParams.set {#MIMEParams.set}

<!-- seed -->


## MIMEParams.entries {#MIMEParams.entries}

<!-- seed -->


## MIMEParams.keys {#MIMEParams.keys}

<!-- seed -->


## MIMEParams.values {#MIMEParams.values}

<!-- seed -->


## MIMEParams.toString {#MIMEParams.toString}

<!-- seed -->
Returns a string representation of an object.

## MIMEParams.toJSON {#MIMEParams.toJSON}

<!-- seed -->


## parseArgs {#parseArgs}

<!-- seed -->
Node's command line parser: GNU-style options, `--`, short groups, tokens.

## defineCommand {#defineCommand}

<!-- seed -->
Define a program's command line (#79): the definition drives parsing (`command.parse(argv)` → typed `Args`),
validation, the generated `--help`, Tab completion in bash and the man page. Export it as `command`.
