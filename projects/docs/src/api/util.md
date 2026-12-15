---
module: util
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# util

Helpers for programs, as in Node.js's `util`: formatting and inspecting values, comparing them, turning functions
that take a callback into functions that give a promise and back, deprecation and debug messages, MIME types, and the
description of a program's command line.

Lua's `util` has the part that means something in Lua: `inspect` (in Lua's syntax), `styleText`, `isDeepStrictEqual`,
`deepcopy`, `parseEnv`, the system errors and the command line. Lua formats with `string.format`; it has no callback
forms (`callbackify`), and deprecation and debug messages are JavaScript's conventions.

### Command lines
`defineCommand` describes a program's command line once: its options, its positional arguments, its subcommands and
examples. From that description the program parses its arguments (typed, with `--help` and a usage error with exit code
2 for a mistake), and when the program exports it as `command`, the shell completes its arguments with Tab and `man`
shows its help. Options are switches, text, numbers or integers (with a smallest and a largest value), or one of a
list of choices; positional arguments may be required, and the last may take the rest of the arguments. An argument
completes as a file, a directory, a program, a device or by a function of the program's own. The shell reads the
description by loading a JavaScript program's module without running it, so the module's top level should only define
things. A program in another language (Lua) it runs in completion mode instead: with `POLYGLOT_COMPLETE` set,
`parse()` prints the candidates (or, with `definition`, the description) and ends the program, so everything before
`parse()` should only define things too, and a program that takes longer than 2 seconds gets no completion. The shell's
`complete <program>` keeps a program's description in `/etc/completions/<name>.json` (`complete -r <name>` removes it),
so it is read from there instead of running the program. In the ROM's own programs the description must be a literal:
the build reads it into a manifest.

## format {#format}

Text from a format and values, as `printf` does: `%s` (text), `%d` and `%i` (numbers, integers), `%f` (a decimal
number), `%j` (JSON), `%o` and `%O` (an inspected value), `%c` (a style, ignored) and `%%`. Values without a
placeholder are added after a space, inspected unless they are text.

## formatWithOptions {#formatWithOptions}

Like `format`, with inspection options for the values it inspects.

## inspect {#inspect}

A readable description of any value, for debugging: objects and lists with their contents, up to a depth, with
circular references marked, broken into lines at a width, optionally coloured. A value may describe itself with a
custom inspection function.

In Lua it takes inspect.lua's options too: `newline` and `indent` (what a table broken over lines puts before each entry,
and one level's indentation) and `process(item, path)`, which is called for every value and whose result is shown
instead (nil leaves a table entry out).

## inherits {#inherits}

Makes the objects of one constructor inherit from those of another, in the style before classes. Deprecated, as in
Node.js.

## promisify {#promisify}

Turns a function whose last argument is a callback (called with an error or a result) into one that gives a promise.

## stripVTControlCharacters {#stripVTControlCharacters}

Text without its terminal escape sequences.

## styleText {#styleText}

Text wrapped in the escape sequences of one or more styles (a colour, bold, underline, …).

## isDeepStrictEqual {#isDeepStrictEqual}

Whether two values are deeply and strictly equal: the same types, prototypes and contents, all the way down.

## deepcopy {#deepcopy}

A deep copy of a value, in Lua: tables are copied with their keys, values and metatables, a table reached twice (also
through a cycle) is copied once, and functions are kept as they are. It is Lua's form of JavaScript's global
`structuredClone`, after Neovim's `vim.deepcopy` and Penlight's `tablex.deepcopy`.

## types {#types}

Checks of a value's built-in type: whether it is a promise, a date, a regular expression, a typed array, a map, a
proxy, and so on.

## callbackify {#callbackify}

Turns a function that gives a promise into one whose last argument is a callback, called with an error or the result.

## deprecate {#deprecate}

Wraps a function so that its first call prints a deprecation warning; given a code, the warning is printed once for
all functions with that code.

## debuglog {#debuglog}

A function that prints debug messages for a section (`SECTION pid: message`, to the error output) while the
environment variable `NODE_DEBUG` names that section (with `*` as a wildcard), and does nothing otherwise.

## debug {#debug}

The same as `debuglog`.

## parseEnv {#parseEnv}

The variables of a `.env` file's text: `KEY=value` lines, with `export`, comments and quotes.

## aborted {#aborted}

A promise that is fulfilled once an abort signal aborts.

## getSystemErrorName {#getSystemErrorName}

The name of a system error number (negative, as Node.js has them): -2 is `ENOENT`.

## getSystemErrorMessage {#getSystemErrorMessage}

The message of a system error number: -2 is "no such file or directory".

## getSystemErrorMap {#getSystemErrorMap}

Every known system error: its number, its name and its message.

## toUSVString {#toUSVString}

Text with every unpaired surrogate replaced by the replacement character U+FFFD.

## TextEncoder {#TextEncoder}

The text encoder, the same as the global one: text to UTF-8 bytes.

## TextEncoder.encoding {#TextEncoder.encoding}

The encoding: always `utf-8`.

## TextEncoder.encode {#TextEncoder.encode}

The UTF-8 bytes of a text.

## TextEncoder.encodeInto {#TextEncoder.encodeInto}

Encodes as much of a text as fits into a byte array (never half a character), and tells how much it read and wrote.

## TextDecoder {#TextDecoder}

The text decoder, the same as the global one: bytes to text, in UTF-8, Latin-1 or windows-1252.

## TextDecoder.encoding {#TextDecoder.encoding}

The decoder's encoding.

## TextDecoder.fatal {#TextDecoder.fatal}

Whether bytes that are not valid make decoding fail instead of giving the replacement character.

## TextDecoder.ignoreBOM {#TextDecoder.ignoreBOM}

Whether a byte order mark at the start is kept in the text.

## TextDecoder.decode {#TextDecoder.decode}

The text of some bytes. Decoding in parts (streaming) keeps a character split between two parts whole.

## MIMEType {#MIMEType}

A MIME type, parsed as the WHATWG standard does: its type, subtype and parameters (`text/plain; charset=utf-8`).

## MIMEType.type {#MIMEType.type}

The type (`text`); can be changed.

## MIMEType.subtype {#MIMEType.subtype}

The subtype (`plain`); can be changed.

## MIMEType.essence {#MIMEType.essence}

The type and subtype: `text/plain`.

## MIMEType.params {#MIMEType.params}

The parameters (`charset=utf-8`).

## MIMEType.toString {#MIMEType.toString}

The MIME type as text.

## MIMEType.toJSON {#MIMEType.toJSON}

The MIME type as text, for JSON.

## MIMEParams {#MIMEParams}

The parameters of a MIME type, by name.

## MIMEParams.delete {#MIMEParams.delete}

Removes a parameter.

## MIMEParams.get {#MIMEParams.get}

The value of a parameter, or nothing.

## MIMEParams.has {#MIMEParams.has}

Whether there is a parameter of a name.

## MIMEParams.set {#MIMEParams.set}

Sets a parameter.

## MIMEParams.entries {#MIMEParams.entries}

The parameters as pairs of name and value.

## MIMEParams.keys {#MIMEParams.keys}

The names of the parameters.

## MIMEParams.values {#MIMEParams.values}

The values of the parameters.

## MIMEParams.toString {#MIMEParams.toString}

The parameters as text (`charset=utf-8`).

## MIMEParams.toJSON {#MIMEParams.toJSON}

The parameters as text, for JSON.

## parseArgs {#parseArgs}

Node.js's command line parser: options in the GNU style (long and short, grouped short options, values), `--` before
positional arguments, and the tokens it read.

## ParseArgsToken {#ParseArgsToken}

An argument as `parseArgs` read it, in the list of tokens.

- `kind` (string): `"option"`, `"positional"` or `"option-terminator"` (the `--`).
- `index` (number): the argument's position in the list of arguments.
- `name` (string, optional): an option's name, long.
- `rawName` (string, optional): an option as written (`-n`, `--name`).
- `value` (string, optional): an option's value, or a positional argument.
- `inlineValue` (boolean, optional): whether the option's value was written in the same argument (`--name=value`).

## defineCommand {#defineCommand}

Describes a program's command line (see Command lines) and gives the command, which parses arguments, prints the help
and reports usage errors. A program exports it as `command`.

## InspectOptions {#InspectOptions}

How `inspect` shows a value.

- `showHidden` (boolean, optional): include properties that are not enumerable; off if not given.
- `depth` (number, or nothing, optional): how many levels deep to show; 2 if not given, nothing or infinity for all.
- `colors` (boolean, optional): colour the output with terminal colour codes; off if not given (the console turns it
  on for a terminal with colours).
- `customInspect` (boolean, optional): let a value show itself through its custom inspect function; on if not given.
- `showProxy` (boolean, optional): show a proxy as a proxy, with its target and handler; off if not given.
- `maxArrayLength` (number, or nothing, optional): the most elements of a list, set or map shown; 100 if not given.
- `maxStringLength` (number, or nothing, optional): the most characters of a string shown; 10 000 if not given.
- `breakLength` (number, optional): the line length at which entries are split over several lines; 80 if not given.
- `compact` (boolean or number, optional): a number (3 if not given) puts that many inner levels on one line; true
  uses as few lines as possible, false a line per entry.
- `sorted` (boolean or function, optional): sort the keys of objects, sets and maps, by a given comparison or by
  default order.
- `getters` (boolean, optional): show the values of getters instead of `[Getter]`.
- `newline` (string, optional, Lua): the text between lines; a newline if not given (inspect.lua's option).
- `indent` (string, optional, Lua): the text of one level of indentation; two spaces if not given.
- `process` (function, optional, Lua): called with each item and its path, gives what to show instead, or nothing to
  leave it out.

## ParsedResults {#ParsedResults}

What `parseArgs` gives.

- `values` (object): the options, by name.
- `positionals` (list of strings): the arguments that are no options.
- `tokens` (list, optional): every argument as a token, in order; only when asked for.

## Command {#Command}

A program's command line, described once with `defineCommand`: it parses arguments, reports a wrong command line, and
gives the usage, the help and the completions.

## Command.definition {#Command.definition}

The description it was made from.

## Command.name {#Command.name}

The program's name: the description's, else the running program's.

## Command.description {#Command.description}

What the program does, from the description; nothing if it has none.

## Command.parse {#Command.parse}

Parses a command line, the program's arguments if none is given. `--help` or `-h` prints the help and ends the program
with exit code 0; a wrong command line prints the program's name, the message and the usage as an error and ends it with
exit code 2.

## Command.tryParse {#Command.tryParse}

Parses a command line without printing anything or ending the program, and gives the arguments or what was wrong. A
given prefix names the program in the messages.

## Command.fail {#Command.fail}

Reports a wrong command line the program found itself, with the program's name and the usage, and ends the program with
exit code 2.

## Command.usage {#Command.usage}

The usage line: the name, the options and the arguments.

## Command.help {#Command.help}

The help text, as `--help` prints it, wrapped at a given width.

## Command.complete {#Command.complete}

The completions for a partial word after the given words (the arguments before it), as the shell's Tab completion offers
them.

## Args {#Args}

A parsed command line, typed by the description it was parsed with.

## Args.has {#Args.has}

Whether an option was given on the command line.

## Args.get {#Args.get}

An option's value: what was given, else its default (false for a flag, an empty list for an option that may repeat, else
nothing).

## Args.values {#Args.values}

The value of every option, by name.

## Args.positionals {#Args.positionals}

The arguments that are no options, by the names the description gives them.

## Args.rest {#Args.rest}

The arguments that are no options, as given, in order.

## Args.subcommand {#Args.subcommand}

The subcommand given and its parsed arguments; nothing if there is none.

## CompletionContext {#CompletionContext}

What a completion function knows about the command line being completed.

- `cwd` (string): the shell's working directory.
- `words` (list of strings): the arguments before the word being completed, of this command or subcommand.
- `showHidden` (boolean, optional): whether names starting with a dot are offered (the `bash.autocompleteHidden`
  setting).
