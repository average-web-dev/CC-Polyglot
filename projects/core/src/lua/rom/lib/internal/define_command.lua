-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- util.defineCommand in Lua (#79, L3a): one definition of a program's command line drives parsing, validation,
--- `--help` and Tab completion. The logic is Java's (`internal/command`), the same as JavaScript's; this wrapper sends
--- the definition as data and keeps what is Lua's: the functions in it (`validate`, `complete`, called when Java asks),
--- the program's name, printing and exiting, the built-in completions and the error objects.
---
---     local command = util.defineCommand({
---         description = "List the files in a directory.",
---         options = { all = { type = "boolean", short = "a", description = "Show hidden files" } },
---         positionals = { { name = "path", complete = "directory" } },
---     })
---     local args = command:parse()       -- --help: the help, exit 0; bad usage: `ls: …`, exit 2
---     args:get("all")                    -- boolean
---     args.positionals.path              -- string or nil
---
--- A Lua table has no order: the options and subcommands are listed by name in the help and in completion.

local native = require("internal/command")
local errors = require("internal/errors")

local EXIT_USAGE = 2
--- Completion mode (bash, for a program it cannot read the definition of): "candidates" or "definition"; see
--- internal/shell/metadata.ts.
local COMPLETE_ENV = "POLYGLOT_COMPLETE"
local COMPLETE_HIDDEN_ENV = "POLYGLOT_COMPLETE_HIDDEN"
local HELP_WIDTH = 79
local KIND = "$kind"

--- Keys whose value is a list, so that an empty table there is an empty list.
local LIST_KEYS = { positionals = true, examples = true, choices = true, default = true }
local LIST = { __list = true }

--- How a definition error's expected type reads in Lua.
local EXPECTED = { object = "table", list = "table", string = "string", command = "a command from util.defineCommand" }

local Command = {}
local Args = {}
Args.__index = Args

--- The definition as data for internal/command: a function becomes a marker with its slot in `functions`, a command
--- (a subcommand) one with its own definition, other values that are no data one of their own.
local function toData(value, functions, key)
    local kind = type(value)
    if kind == "function" then
        functions[#functions + 1] = value
        return { [KIND] = "function", slot = #functions - 1 }
    end
    if kind == "table" then
        if getmetatable(value) == Command then
            return { [KIND] = "command", spec = toData(rawget(value, "definition"), functions) }
        end
        if next(value) == nil then return LIST_KEYS[key] and setmetatable({}, LIST) or {} end
        local out = {}
        for k, v in pairs(value) do out[k] = toData(v, functions, k) end
        return out
    end
    if kind == "userdata" or kind == "thread" then return { [KIND] = "other" } end
    return value
end

--- Raise what Java found wrong with a definition, naming the value as it is in the definition (lists from 1).
local function raise(definition, err)
    local where, value = "definition", definition
    for _, key in ipairs(err.path) do
        if type(key) == "number" then
            where = where .. "[" .. (key + 1) .. "]"
            key = key + 1
        else
            where = where .. "." .. key
        end
        value = type(value) == "table" and value[key] or nil
    end
    if err.value ~= nil then value = err.value end
    -- Level 3: util.defineCommand, which got the definition (raise ← new ← defineCommand).
    if err.kind == "type" then errors.raise(errors.invalidArgType(where, EXPECTED[err.expected], value, 3)) end
    errors.raise(errors.invalidArgValue(where, value, (string.gsub(err.reason, "array", "list")), 3))
end

local function usageError(message, command, usage)
    return errors.new("UsageError", "ERR_USAGE", message, 2, { command = command, usage = usage })
end

local function toArgs(data)
    local names = {}
    for _, name in ipairs(data.names) do names[name] = true end
    local given = {}
    for _, name in ipairs(data.given) do given[name] = true end
    local sub = data.subcommand
    return setmetatable({
        values = data.values,
        positionals = data.positionals,
        rest = data.rest,
        subcommand = sub ~= nil and { name = sub.name, args = toArgs(sub.args) } or nil,
        _names = names,
        _given = given,
    }, Args)
end

--- Whether the option was given on the command line.
function Args:has(name)
    return self._given[name] == true
end

--- The option's value: what was given, else its default (false for a flag, {} for `multiple`, else nil).
function Args:get(name)
    if not self._names[name] then
        errors.raise(errors.invalidArgValue("name", name, "is not an option of this command"))
    end
    return self.values[name]
end

Command.__index = function(self, key)
    if key == "name" then
        local definition = rawget(self, "definition")
        if type(definition) == "table" and definition.name ~= nil then return definition.name end
        local file = process.argv[2] or "program"
        return (string.gsub(string.gsub(file, "^.*/", ""), "%.lua$", ""))
    end
    if key == "description" then
        local definition = rawget(self, "definition")
        return type(definition) == "table" and definition.description or nil
    end
    return Command[key]
end

local function new(definition)
    local functions = {}
    local data = toData(definition, functions)
    if data == nil then data = { [KIND] = "null" } end
    local defined = native.define(data, { tables = true })
    if defined.error ~= nil then raise(definition, defined.error) end
    return setmetatable({ definition = definition, _native = defined.command, _functions = functions, _data = data },
        Command)
end

--- `Usage: name [options] <a> [b...]`.
function Command:usage(prefix)
    return self._native:usage(prefix or self.name)
end

--- The generated help: usage, description, arguments, options, commands, examples.
function Command:help(prefix, width)
    return self._native:help(prefix or self.name, width or HELP_WIDTH)
end

local function programArgs()
    local args = {}
    for i = 3, #process.argv do args[#args + 1] = process.argv[i] end
    return args
end

--- Parse without printing or exiting: `{ ok = true, args }`, `{ ok = false, help, command }` or
--- `{ ok = false, error, command }`.
function Command:tryParse(argv, prefix)
    argv = argv or programArgs()
    if type(argv) ~= "table" then errors.raise(errors.invalidArgType("argv", "table", argv)) end
    local words = setmetatable({}, LIST)
    for i, word in ipairs(argv) do words[i] = tostring(word) end
    prefix = prefix or self.name
    -- Java stops at each validation function it needs a verdict of; the verdicts so far go with the next try.
    local verdicts = setmetatable({}, LIST)
    while true do
        local result = self._native:tryParse(words, prefix, HELP_WIDTH, verdicts)
        if result.kind == "validate" then
            local verdict = self._functions[result.slot + 1](result.value)
            verdicts[#verdicts + 1] = verdict == true or (type(verdict) == "string" and verdict) or false
        elseif result.kind == "ok" then
            return { ok = true, args = toArgs(result.args) }
        elseif result.kind == "help" then
            return { ok = false, help = result.help, command = result.command }
        else
            return { ok = false, error = usageError(result.message, result.command, result.usage), command = result.command }
        end
    end
end

local function report(err)
    local command = err.command
    local space = string.find(command, " ", 1, true)
    local head = space and string.sub(command, 1, space - 1) .. ": " .. string.sub(command, space + 1) .. ": "
        or command .. ": "
    process.stderr:write(head .. err.message .. "\n")
    process.stderr:write(err.usage .. "\nTry '" .. command .. " --help' for more information.\n")
end

--- Parse the command line (default: the program's arguments). `--help` / `-h` prints the help and ends the program
--- (exit code 0); a wrong command line prints `prog: message` and the usage on stderr and ends it with exit code 2.
function Command:parse(argv)
    local mode = process.env[COMPLETE_ENV]
    if mode == "candidates" or mode == "definition" then self:_completionMode(mode, argv or programArgs()) end
    local outcome = self:tryParse(argv)
    if outcome.ok then return outcome.args end
    if outcome.help ~= nil then
        process.stdout:write(outcome.help .. "\n")
        process.exit(0)
    end
    report(outcome.error)
    process.exit(EXIT_USAGE)
end

--- Completion mode: print the candidates for the last word, or the definition, and exit.
function Command:_completionMode(mode, argv)
    if mode == "definition" then
        process.stdout:write(native.manifest(self._data, { tables = true }) .. "\n")
    else
        local words = {}
        for i, word in ipairs(argv) do words[i] = tostring(word) end
        local partial = table.remove(words) or ""
        local candidates = self:complete(words, partial, { showHidden = process.env[COMPLETE_HIDDEN_ENV] == "1" })
        if #candidates > 0 then process.stdout:write(table.concat(candidates, "\n") .. "\n") end
    end
    process.exit(0)
end

--- Report a wrong command line found by the program itself (`prog: message`, the usage) and exit with code 2.
function Command:fail(message)
    report(usageError(message, self.name, self:usage()))
    process.exit(EXIT_USAGE)
end

--- Tab completion: the candidates for `partial`, the word being typed, after `words` (the arguments before it,
--- without the program's name). `context`: `cwd`, `showHidden`.
function Command:complete(words, partial, context)
    context = context or {}
    local cwd = context.cwd or process.cwd()
    local given = setmetatable({}, LIST)
    for i, word in ipairs(words) do given[i] = tostring(word) end
    local result = self._native:complete(given, partial)
    if result.kind == "call" then
        local ctx = { cwd = cwd, words = result.words, showHidden = context.showHidden }
        local candidates = self._functions[result.slot + 1](result.partial, ctx)
        local list = setmetatable({}, LIST)
        if type(candidates) == "table" then
            for i, candidate in ipairs(candidates) do list[i] = tostring(candidate) end
        end
        result = self._native:complete(given, partial, list)
    end
    if result.kind == "builtin" then
        local ctx = { cwd = cwd, words = result.words, showHidden = context.showHidden }
        local out = {}
        for i, value in ipairs(require("internal/completion").completeKind(result.builtin, result.partial, ctx)) do
            out[i] = result.prefix .. value
        end
        return out
    end
    return result.kind == "done" and result.candidates or {}
end

local defineCommand = {}

--- util.defineCommand.
function defineCommand.defineCommand(definition)
    return new(definition)
end

--- Whether `value` is a command made by defineCommand.
function defineCommand.isCommand(value)
    return type(value) == "table" and getmetatable(value) == Command
end

return defineCommand
