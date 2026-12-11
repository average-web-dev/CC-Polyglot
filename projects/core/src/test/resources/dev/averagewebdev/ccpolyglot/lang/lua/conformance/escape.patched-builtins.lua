-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Metamethods and patched built-ins must not run while values are converted.
local ran = 0
local function count() ran = ran + 1 end
local meta = {
    __index = function() count() end, __newindex = function() count() end, __len = function() count() return 0 end,
    __pairs = function() count() return next, {}, nil end, __ipairs = function() count() return next, {}, nil end,
    __tostring = function() count() return "patched" end, __eq = function() count() return true end,
}
local value = setmetatable({ b = setmetatable({ 1, 2 }, meta), c = "x" }, meta)
local echo, setOutput = conformance.echo, kernel.setOutput
local saved = { next = next, pairs = pairs, ipairs = ipairs, rawget = rawget, rawlen = rawlen, tostring = tostring }
next, pairs, ipairs, rawget, rawlen, tostring = count, count, count, count, count, count
local copy = echo(value)
local plain = pcall(setOutput, { write = function() end })
local marked = pcall(setOutput, setmetatable({}, { __handle = kernel }))
for name, f in saved.pairs(saved) do _G[name] = f end
if ran ~= 0 then fail("patches ran " .. ran .. " times") end
if getmetatable(copy) ~= nil or rawget(copy, "c") ~= "x" or rawlen(copy.b) ~= 2 or copy.b[2] ~= 2 then fail("the copy") end
if plain or marked then fail("a forged handle was taken") end
reply("ok")
