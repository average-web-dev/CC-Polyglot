-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta util

---Node's util, the part that means something in Lua: format and inspect (values in Lua's syntax), styleText, deep
---equality, callbackify, deprecate, debuglog, parseEnv, the system errors and parseArgs.
---@class UtilModule
local util = {}

---Options of `inspect` (and `formatWithOptions`).
---@class InspectOptions
---@field depth? number How many levels of nested tables are shown (default 2; `math.huge`: all).
---@field breakLength? number A table longer than this is written over several lines (default 80).
---@field colors? boolean Colour the output with ANSI codes (default false).
---@field maxArrayLength? number List entries shown (default 100).
---@field maxStringLength? number Characters of a string shown (default 10000).

---What `parseArgs` returns.
---@class ParsedResults
---@field values table<string, string|boolean|string[]|boolean[]> The options by long name.
---@field positionals string[] The positional arguments.
---@field tokens? ParseArgsToken[] The tokens, with `tokens = true`.

---A token of `parseArgs`: `kind` "option", "positional" or "option-terminator"; `index` counts from 1.
---@class ParseArgsToken
---@field kind "option"|"positional"|"option-terminator"
---@field index integer
---@field name? string
---@field rawName? string
---@field value? string
---@field inlineValue? boolean

---printf-like formatting: `%s %d %i %f %j %o %O %c %%`; extra arguments are appended (inspected unless strings).
---@param format? any
---@param ... any
---@return string
function util.format(format, ...) end

---`format` with the options of `inspect`.
---@param inspectOptions InspectOptions
---@param format? any
---@param ... any
---@return string
function util.formatWithOptions(inspectOptions, format, ...) end

---A value as Lua writes it, for debugging: `{ 1, 2 }`, `{ a = 1 }`, `<function>`, `<cycle>`; a table with
---`__tostring` as that gives it.
---@param value any
---@param options? InspectOptions
---@return string
function util.inspect(value, options) end

---Remove ANSI escape sequences.
---@param str string
---@return string
function util.stripVTControlCharacters(str) end

---Wrap `text` in the ANSI codes of one or more styles: `styleText("red", "error")`.
---@param format string|string[]
---@param text string
---@return string
function util.styleText(format, text) end

---Deep equality: tables with the same metatable and equal entries (keys by identity); nan equals nan.
---@param a any
---@param b any
---@return boolean
function util.isDeepStrictEqual(a, b) end

---A deep copy of `value` (Lua's form of JS's structuredClone, after vim.deepcopy and Penlight's tablex.deepcopy):
---tables are copied with their keys, values and metatables, a table reached twice (also through a cycle) is copied
---once, and functions, coroutines and userdata are kept as they are. json.null and json.empty_array stay themselves.
---@generic T
---@param value T
---@return T
function util.deepcopy(value) end

---The callback form of a function that may wait: the returned function takes `function(err, ...)` last and runs
---`fn` with the other arguments as a task of its own.
---@param fn fun(...: any): ...
---@return fun(...: any)
function util.callbackify(fn) end

---Wrap `fn` so that its first call prints a DeprecationWarning; with `code`, once for every function sharing it.
---@generic F: function
---@param fn F
---@param msg string
---@param code? string
---@return F
function util.deprecate(fn, msg, code) end

---A logger (call it like a function) writing `SECTION pid: message` to stderr while NODE_DEBUG names the section
---(`*` wildcards); `enabled` tells whether it writes.
---@param section string
---@param callback? fun(logger: DebugLogger)
---@return DebugLogger
function util.debuglog(section, callback) end

---Alias of debuglog.
---@param section string
---@param callback? fun(logger: DebugLogger)
---@return DebugLogger
function util.debug(section, callback) end

---@class DebugLogger
---@overload fun(...: any)
---@field enabled boolean Whether NODE_DEBUG names this logger's section.

---Parse the content of a `.env` file (`KEY=value`, `export`, comments, quotes).
---@param content string
---@return table<string, string>
function util.parseEnv(content) end

---The name of a (negative) system error number: `-2` → `"ENOENT"`.
---@param err integer
---@return string
function util.getSystemErrorName(err) end

---The message of a (negative) system error number: `-2` → `"no such file or directory"`.
---@param err integer
---@return string
function util.getSystemErrorMessage(err) end

---Every known system error: `{ [errno] = { name, message } }`.
---@return table<integer, string[]>
function util.getSystemErrorMap() end

---Node's command line parser: GNU-style options, `--`, short groups, tokens. `config`: `args` (default: the
---program's arguments), `options` (`{ name = { type = "string"|"boolean", short?, multiple?, default? } }`),
---`strict` (default true), `allowPositionals` (default: not strict), `allowNegative`, `tokens`.
---@param config? table
---@return ParsedResults
function util.parseArgs(config) end

---What tab completion knows about the line besides the word being completed.
---@class CompletionContext
---@field cwd? string The working directory.
---@field words? string[] The words before the one being completed (of this command or subcommand).
---@field showHidden? boolean Whether names starting with a dot are candidates.

---A parsed command line.
---@class Args
---@field values table<string, any> Every option's value (nil for one without a value or default).
---@field positionals table<string, any> The positionals by name.
---@field rest string[] The positionals as given, in order.
---@field subcommand? { name: string, args: Args } The subcommand given and its arguments.
local Args = {}

---Whether the option was given on the command line.
---@param name string
---@return boolean
function Args:has(name) end

---The option's value: what was given, else its default (false for a flag, {} for `multiple`, else nil).
---@param name string
---@return any
function Args:get(name) end

---A command line made by `util.defineCommand`.
---@class Command
---@field definition table The definition.
---@field name string The program's name (the definition's, else the running program's file name).
---@field description? string
local Command = {}

---Parse a command line (default: the program's arguments). `--help` / `-h` prints the help and exits with code 0;
---a wrong command line prints `prog: message` and the usage on stderr and exits with code 2.
---@param argv? string[]
---@return Args
function Command:parse(argv) end

---Parse without printing or exiting: `{ ok = true, args }`, `{ ok = false, help, command }` or
---`{ ok = false, error, command }` (`error.code` "ERR_USAGE", with `command` and `usage`).
---@param argv? string[]
---@param prefix? string The name in messages.
---@return table
function Command:tryParse(argv, prefix) end

---Report a wrong command line found by the program (`prog: message`, the usage) and exit with code 2.
---@param message string
function Command:fail(message) end

---`Usage: name [options] <args>`.
---@param prefix? string
---@return string
function Command:usage(prefix) end

---The generated help text.
---@param prefix? string
---@param width? integer
---@return string
function Command:help(prefix, width) end

---Tab completion: the candidates for `partial` after `words` (the arguments before it). `context`: `cwd` (default:
---the working directory) and `showHidden`; `words` is filled in.
---@param words string[]
---@param partial string
---@param context? CompletionContext
---@return string[]
function Command:complete(words, partial, context) end

---Describe a program's command line once: parsing, validation, `--help` and Tab completion come from it. The
---definition: `name`, `description`, `options` (`{ name = { type = "string"|"boolean"|"number"|"integer", short,
---multiple, default, choices, min, max, description, placeholder, validate, complete } }`, listed by name),
---`positionals` (`{ { name, required, variadic, passthrough, type, choices, min, max, description, placeholder,
---validate, complete } }`), `subcommands` (`{ name = util.defineCommand({…}) }`) and `examples`. `complete` is a
---function `(partial, ctx) → candidates` or one of "file", "directory", "program", "device"; `validate` returns
---true, or a message.
---@param definition table
---@return Command
function util.defineCommand(definition) end

return util
