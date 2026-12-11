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

return util
