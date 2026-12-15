-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta util

---Node's util, the part that means something in Lua: inspect (values in Lua's syntax, inspect.lua's options),
---styleText, deep equality, deepcopy, parseEnv, the system errors and parseArgs. Lua formats with `string.format`.
---@class UtilModule
local util = {}

---Options of `inspect`: inspect.lua's (`depth`, `newline`, `indent`, `process`) and Node's extras.
---@class InspectOptions
---@field depth? number How many levels of nested tables are shown (default 2; `math.huge`: all).
---@field newline? string What a table written over several lines puts before each entry (default "\n").
---@field indent? string The indentation of one level (default two spaces).
---@field process? fun(item: any, path: any[]): any Called for every value (the root's path is `{}`); its result is shown instead, nil leaves a table entry out. Works on a copy.
---@field breakLength? number A table longer than this is written over several lines (default 80).
---@field compact? boolean|number `true`: a table goes on one line whenever it fits; `false`: never; a number: only when it holds fewer than that many levels of tables written out (default 3).
---@field customInspect? boolean Show a table's `__tostring` instead of its entries (default true).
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
