-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The runtime of one Lua process (Phase 20.1): what a script sees before the CraftOS environment (20.2) is built on
-- top. Called once with the host's functions, which stay local to this chunk.
local host = ...
local write, exit, native = host.write, host.exit, host.native
local select, tostring, type, concat = select, tostring, type, table.concat

local function joined(...)
    local n = select("#", ...)
    local parts = {}
    for i = 1, n do parts[i] = tostring((select(i, ...))) end
    return concat(parts, "\t")
end

--- Write the arguments to standard output, separated by tabs, with a newline.
function print(...)
    write(1, joined(...) .. "\n")
end

--- Write the arguments to standard error, separated by tabs, with a newline.
function printError(...)
    write(2, joined(...) .. "\n")
end

io = {
    --- Write strings and numbers to standard output.
    write = function(...)
        for i = 1, select("#", ...) do
            local value = select(i, ...)
            local kind = type(value)
            if kind ~= "string" and kind ~= "number" then
                error("bad argument #" .. i .. " to 'write' (string expected, got " .. kind .. ")", 2)
            end
            write(1, tostring(value))
        end
    end,
}

os = {
    --- End the process with an exit code (0 by default).
    exit = function(code)
        if code == true or code == nil then code = 0 elseif code == false then code = 1 end
        exit(code)
    end,
    getpid = function() return host.pid end,
}

local loaded = {}

--- A native module (`internal/fs` & co.) as a table of its functions.
function require(name)
    if type(name) ~= "string" then error("bad argument #1 to 'require' (string expected, got " .. type(name) .. ")", 2) end
    local module = loaded[name]
    if module == nil then
        module = native(name)
        if module == nil then error("module '" .. name .. "' not found", 2) end
        loaded[name] = module
    end
    return module
end
