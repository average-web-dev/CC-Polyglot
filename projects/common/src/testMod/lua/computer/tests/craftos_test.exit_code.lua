-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- `craftos -s` as a step of a script (20.9): the arguments reach the CC script as they are, an error is exit code 1
-- with CC's message on the output, a script that ends normally is 0.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

local function run(command)
    local pipe = assert(io.popen(command .. " 2>&1"))
    local output = pipe:read("a")
    local _, how, code = pipe:close()
    return how, code, output
end

local function eq(expected, actual, message)
    if expected ~= actual then
        error(message .. ": expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

save("/args.lua", 'local args = { ... }\nprint(#args .. ":" .. table.concat(args, "|"))\n')
save("/fail.lua", 'error("it broke")\n')

local how, code, output = run("craftos -s /args.lua one 'two words'")
eq("exit", how, "args: how")
eq(0, code, "args: the exit code")
eq("string", type(output:find("2:one|two words", 1, true) and output), "args: " .. output)

how, code, output = run("craftos -s /fail.lua")
eq("exit", how, "fail: how")
eq(1, code, "fail: the exit code")
eq("string", type(output:find("fail.lua:1: it broke", 1, true) and output), "fail: " .. output)

how, code = run("craftos -s /missing.lua")
eq(1, code, "a missing script")
