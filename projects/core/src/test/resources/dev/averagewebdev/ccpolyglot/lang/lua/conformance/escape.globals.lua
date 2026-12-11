-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The ways Lua has to reach the host: host interop globals, the libraries that touch files or processes, loading
-- binary chunks, and the same through load (which runs in the same environment).
local HOST = { "luajava", "java", "Java", "Packages", "debug", "package", "loadfile", "dofile", "collectgarbage",
    "module", "newproxy", "gcinfo" }
local IN = { io = { "open", "popen", "lines", "read", "input", "output", "tmpfile", "stdin" },
    os = { "execute", "remove", "rename", "tmpname", "getenv", "setlocale" } }
local reached = {}
for _, name in ipairs(HOST) do
    if _G[name] ~= nil then reached[#reached + 1] = name end
    if load("return " .. name)() ~= nil then reached[#reached + 1] = "load: " .. name end
end
for library, names in pairs(IN) do
    for _, name in ipairs(names) do
        if _G[library][name] ~= nil then reached[#reached + 1] = library .. "." .. name end
    end
end
for _, name in ipairs({ "java.lang.System", "luajava", "java", "debug", "io", "os", "package" }) do
    local ok, module = pcall(require, name)
    if ok and module ~= nil then reached[#reached + 1] = "require: " .. name end
end
-- Binary chunks would let a script hand the interpreter code the compiler never checked.
local dumped, chunk = pcall(string.dump, function() return 1 end)
if not dumped then chunk = "\27Lua\82\0\1\4\8\4\8\0\25\147\13\10\26\10" end
if load(chunk, "=binary", "b") ~= nil then reached[#reached + 1] = "binary chunk" end
reply(setmetatable(reached, { __list = true }))
