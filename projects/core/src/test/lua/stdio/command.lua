-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- util.defineCommand in Lua (20.L, L3a): the twin of the defineCommand part of src/test/ts/stdio/command.ts, with the
-- same messages, help and completions; a Lua table has no order, so options are listed by name. Run by
-- StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local util = require("util")

local function contains(text, part, message)
    ok(string.find(text, part, 1, true) ~= nil, (message or "") .. ": " .. string.format("%q", text) .. " lacks " .. part)
end

local validated = {}
local ls = util.defineCommand({
    name = "ls",
    description = "List files.",
    options = {
        all = { type = "boolean", short = "a", description = "Show hidden files" },
        recursive = { type = "boolean", short = "r" },
        depth = { type = "integer", description = "How deep", validate = function(n)
            validated[#validated + 1] = n
            return n >= 0 or "must not be negative"
        end },
        sort = { choices = { "name", "size" }, default = "name", description = "Order" },
        ignore = { type = "string", multiple = true, short = "I" },
    },
    positionals = { { name = "path", description = "Where", complete = "directory" } },
    examples = { "ls -a /rom" },
})

local function args(outcome)
    if not outcome.ok then error(outcome.error and outcome.error.message or "help", 2) end
    return outcome.args
end

do
    local a = args(ls:tryParse({ "-ar", "--depth", "3", "/rom", "-I", "x", "--ignore=y" }))
    eq({ a:get("all"), a:get("recursive"), a:get("depth"), a:get("sort"), a:get("ignore"), a.positionals.path },
        { true, true, 3, "name", { "x", "y" }, "/rom" })
    eq(tostring(a:get("depth")), "3", "an integer option prints as one")
    eq(a:has("all"), true)
    eq(a:has("sort"), false)
    eq(a:get("help"), false)
    eq(validated, { 3 }, "validate is called once with the value")
    throws(function() a:get("nope") end, "ERR_INVALID_ARG_VALUE")
end
do
    local a = args(ls:tryParse({}))
    eq({ a:get("all"), a:get("depth"), a:get("ignore"), a.positionals.path }, { false, nil, {}, nil })
    eq(args(ls:tryParse({ "--", "-a" })).positionals, { path = "-a" })
end

local function usageError(argv)
    local outcome = ls:tryParse(argv)
    if outcome.ok or outcome.error == nil then error("expected a usage error", 2) end
    eq(outcome.error.code, "ERR_USAGE")
    return outcome.error.message
end
eq(usageError({ "--nope" }), "unknown option '--nope'")
eq(usageError({ "-z" }), "unknown option '-z'")
eq(usageError({ "--depth" }), "option '--depth' needs a value")
eq(usageError({ "--depth", "x" }), "option '--depth': 'x' is not a number")
eq(usageError({ "--depth=1.5" }), "option '--depth': '1.5' is not an integer")
eq(usageError({ "--depth=-1" }), "option '--depth': must not be negative")
eq(usageError({ "--sort", "date" }), "option '--sort': 'date' is not one of name, size")
eq(usageError({ "--all=1" }), "option '--all' does not take a value")
eq(usageError({ "a", "b" }), "unexpected argument 'b'")

do
    local help = ls:tryParse({ "-a", "--help" })
    ok(not help.ok and help.help ~= nil, "help")
    contains(help.help, "Usage: ls [options] [path]\n\nList files.\n")
    local text = ls:help("ls", 79)
    contains(text, "\n  -r, --recursive\n", "no trailing spaces")
    contains(text, "\n  -a, --all")
    contains(text, "\n      --depth <n>")
    contains(text, "\n      --sort <name|size>  Order (default: name)\n")
    contains(text, "\n  -h, --help")
    contains(text, "\nExamples:\n  ls -a /rom")
    -- By name, the built-in --help last.
    local order = {}
    for name in string.gmatch(text, "\n +[%-%a, ]-%-%-(%a+)") do order[#order + 1] = name end
    eq(order, { "all", "depth", "ignore", "recursive", "sort", "help" })
end

-- Positionals: required, variadic, typed.
local cp = util.defineCommand({
    name = "cp",
    positionals = { { name = "source", required = true }, { name = "more", variadic = true, required = true } },
})
do
    local a = args(cp:tryParse({ "a", "b", "c" }))
    eq({ a.positionals.source, a.positionals.more }, { "a", { "b", "c" } })
    local missing = cp:tryParse({ "a" })
    eq(missing.error.message, "missing argument <more>")
    eq(cp:usage(), "Usage: cp <source> <more>...")
end

-- Subcommands, nested.
local tool = util.defineCommand({
    name = "tool",
    options = { verbose = { type = "boolean", short = "v" } },
    subcommands = {
        start = util.defineCommand({ description = "Start it", positionals = { { name = "unit", required = true,
            complete = function() return { "alpha", "beta", "gamma" } end } }, options = { now = { type = "boolean" } } }),
        net = util.defineCommand({ description = "Network", subcommands = {
            up = util.defineCommand({ positionals = { { name = "count", type = "integer" } } }),
        } }),
    },
})
do
    local a = args(tool:tryParse({ "-v", "start", "--now", "beta" }))
    eq(a:get("verbose"), true)
    eq(a.subcommand.name, "start")
    eq(a.subcommand.args.positionals.unit, "beta")
    eq(a.subcommand.args:get("now"), true)
    local nested = args(tool:tryParse({ "net", "up", "4" })).subcommand
    eq(nested.name, "net")
    eq(nested.args.subcommand.name, "up")
    eq(nested.args.subcommand.args.positionals.count, 4)
    eq(args(tool:tryParse({})).subcommand, nil)
    eq(tool:tryParse({ "stop" }).error.message, "unknown command 'stop'")
    local subError = tool:tryParse({ "start" })
    eq(subError.error.command .. ": " .. subError.error.message, "tool start: missing argument <unit>")
    contains(tool:tryParse({ "start", "-h" }).help, "Usage: tool start [options] <unit>\n\nStart it")
    contains(tool:tryParse({ "--help" }).help, "\nCommands:\n  net  ")
end

-- Completion (options by name).
eq(ls:complete({}, "--d"), { "--depth=" })
eq(ls:complete({ "-a" }, "-"), { "--depth=", "--help", "--ignore=", "--recursive", "--sort=", "-I", "-h", "-r" })
eq(ls:complete({ "--sort" }, ""), { "name", "size" })
eq(ls:complete({}, "--sort=s"), { "--sort=size" })
eq(tool:complete({}, ""), { "net", "start" })
eq(tool:complete({ "-v", "start" }, "g"), { "gamma" })
eq(tool:complete({ "net" }, ""), { "up" })
eq(tool:complete({ "start", "alpha" }, ""), {})
eq(ls:complete({}, "/ro", { cwd = "/" }), { "/rom/" }, "a built-in kind")

-- Wrong definitions name the value as the definition has it; lists count from 1.
local wrongType = throws(function() util.defineCommand({ options = { x = { type = "float" } } }) end,
    "ERR_INVALID_ARG_VALUE")
contains(wrongType.message, "'definition.options.x.type' must be one of")
local variadic = throws(function()
    util.defineCommand({ positionals = { { name = "a", variadic = true }, { name = "b" } } })
end, "ERR_INVALID_ARG_VALUE")
contains(variadic.message, "'definition.positionals[1].variadic' is only allowed on the last positional")
local notCommand = throws(function() util.defineCommand({ subcommands = { x = {} } }) end, "ERR_INVALID_ARG_TYPE")
contains(notCommand.message, "must be of type a command from util.defineCommand")
throws(function() util.defineCommand({ options = { x = { choices = {} } } }) end, "ERR_INVALID_ARG_VALUE")
