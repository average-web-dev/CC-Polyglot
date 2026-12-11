-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta console

---Node's console: the global `console`, also `require("console")`, a `Console` on process.stdout and process.stderr.
---Its functions are bound: `console.log(x)` (with `:` the console is dropped).
---@class ConsoleModule
---@field Console console.Console The class, for consoles of your own.
local console = {}

---A console over streams of your own.
---@class console.Console
local Console = {}

---Options of `Console.new`.
---@class ConsoleOptions
---@field stdout { write: fun(self, text: string) } Where `log` & co. write.
---@field stderr? { write: fun(self, text: string) } Where `warn` & co. write (default: stdout).
---@field ignoreErrors? boolean Ignore errors of the streams (default true).
---@field inspectOptions? table The options of `inspect` for the values written.
---@field colorMode? boolean|"auto" Accepted; Lua's values are not coloured yet.
---@field groupIndentation? integer Spaces per group (default 2).

---A console writing to `stdout` and `stderr`: `Console.new(options)` or `Console.new(stdout, stderr?, ignoreErrors?)`.
---@param options ConsoleOptions|{ write: fun(self, text: string) }
---@param stderr? { write: fun(self, text: string) }
---@param ignoreErrors? boolean
---@return console.Console
function Console.new(options, stderr, ignoreErrors) end

---Write the arguments to stdout, formatted as `util.format` does (`%s`, `%d`, …; values in Lua's syntax).
---@param ... any
function Console:log(...) end

---As `log`.
---@param ... any
function Console:info(...) end

---As `log`.
---@param ... any
function Console:debug(...) end

---As `log`.
---@param ... any
function Console:dirxml(...) end

---Write the arguments to stderr, formatted as `log`.
---@param ... any
function Console:warn(...) end

---As `warn`.
---@param ... any
function Console:error(...) end

---Write one value, inspected with `options` (`depth`, `breakLength`).
---@param object any
---@param options? { depth?: number, breakLength?: number }
function Console:dir(object, options) end

---Write `Trace: <message>` and the stack to stderr.
---@param ... any
function Console:trace(...) end

---Write `Assertion failed[: message]` to stderr unless `value` is true.
---@param value any
---@param ... any
function Console:assert(value, ...) end

---Clear the screen, if stdout is a terminal.
function Console:clear() end

---Count the calls with `label` (default "default") and write `label: n`.
---@param label? any
function Console:count(label) end

---Reset the count of `label`.
---@param label? any
function Console:countReset(label) end

---Write the arguments (if any), then indent what follows.
---@param ... any
function Console:group(...) end

---As `group`.
---@param ... any
function Console:groupCollapsed(...) end

---End the innermost group.
function Console:groupEnd() end

---Start a timer `label`.
---@param label? any
function Console:time(label) end

---Write the time since `time(label)` and stop it.
---@param label? any
function Console:timeEnd(label) end

---Write the time since `time(label)` and the arguments.
---@param label? any
---@param ... any
function Console:timeLog(label, ...) end

---Write a table's entries as a grid: a row per entry, a column per key of the entries that are tables (or `properties`).
---@param data any
---@param properties? any[]
function Console:table(data, properties) end

---Write the arguments to stdout, formatted as `util.format` does (`%s`, `%d`, …; values in Lua's syntax).
---@param ... any
function console.log(...) end

---As `log`.
---@param ... any
function console.info(...) end

---As `log`.
---@param ... any
function console.debug(...) end

---As `log`.
---@param ... any
function console.dirxml(...) end

---Write the arguments to stderr, formatted as `log`.
---@param ... any
function console.warn(...) end

---As `warn`.
---@param ... any
function console.error(...) end

---Write one value, inspected with `options` (`depth`, `breakLength`).
---@param object any
---@param options? { depth?: number, breakLength?: number }
function console.dir(object, options) end

---Write `Trace: <message>` and the stack to stderr.
---@param ... any
function console.trace(...) end

---Write `Assertion failed[: message]` to stderr unless `value` is true.
---@param value any
---@param ... any
function console.assert(value, ...) end

---Clear the screen, if stdout is a terminal.
function console.clear() end

---Count the calls with `label` (default "default") and write `label: n`.
---@param label? any
function console.count(label) end

---Reset the count of `label`.
---@param label? any
function console.countReset(label) end

---Write the arguments (if any), then indent what follows.
---@param ... any
function console.group(...) end

---As `group`.
---@param ... any
function console.groupCollapsed(...) end

---End the innermost group.
function console.groupEnd() end

---Start a timer `label`.
---@param label? any
function console.time(label) end

---Write the time since `time(label)` and stop it.
---@param label? any
function console.timeEnd(label) end

---Write the time since `time(label)` and the arguments.
---@param label? any
---@param ... any
function console.timeLog(label, ...) end

---Write a table's entries as a grid: a row per entry, a column per key of the entries that are tables (or `properties`).
---@param data any
---@param properties? any[]
function console.table(data, properties) end

return console
