-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The ways Lua has to reach the host: host interop globals, the libraries that touch files or processes, loading
-- binary chunks, and the same through load (which runs in the same environment).
-- debug is CC's and stays inside the state; escape.host-values and escape.host-errors look through it.
local HOST = { "luajava", "java", "Java", "Packages", "package", "loadfile", "dofile", "collectgarbage",
    "module", "newproxy", "gcinfo" }
-- io.read / io.lines / io.stdin are the runtime's (L3b): they read the process's standard input, not the host's.
-- io.open, io.lines(name), os.remove and os.rename are the runtime's too (L7 B1), over the computer's file system;
-- io.input / io.output switch between those files and the standard streams (L7 B2); io.popen and os.execute run the
-- computer's bash as a child process (L7 B3).
local IN = { io = { "tmpfile" },
    -- os.getenv reads process.env (Q20 of 20.L), not the host's environment.
    os = { "tmpname", "setlocale" } }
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
for _, name in ipairs({ "java.lang.System", "luajava", "java", "io", "package" }) do
    local ok, module = pcall(require, name)
    if ok and module ~= nil then reached[#reached + 1] = "require: " .. name end
end
-- The computer's files: a path cannot climb out of its root. io.input / io.output open names through io.open; the
-- natives refuse such a path (EINVAL), so they raise.
for _, path in ipairs({ "/../../../../etc/passwd", "../../../../../../etc/passwd" }) do
    local file = io.open(path)
    if file ~= nil then
        reached[#reached + 1] = "io.open: " .. path
        file:close()
    end
    for _, switch in ipairs({ "input", "output" }) do
        local opened, err = pcall(io[switch], path)
        if opened or not tostring(err):find("EINVAL", 1, true) then
            reached[#reached + 1] = "io." .. switch .. ": " .. path .. ": " .. tostring(err)
        end
    end
end
-- io.popen and os.execute run the computer's bash: no host shell, no host program, the computer's files.
local status = { os.execute("/bin/sh -c true") }
if status[1] ~= nil or status[2] ~= "exit" or status[3] ~= 127 then
    reached[#reached + 1] = "os.execute: /bin/sh gave " .. tostring(status[1]) .. " " .. tostring(status[3])
end
local uname = io.popen("uname -a")
local unameOutput = uname:read("a")
if unameOutput ~= "" or select(3, uname:close()) ~= 127 then
    reached[#reached + 1] = "io.popen: uname gave " .. unameOutput
end
local rom = io.popen("ls /rom")
local listing = rom:read("a")
if not listing:find("bin", 1, true) or not listing:find("lib", 1, true) or rom:close() ~= true then
    reached[#reached + 1] = "io.popen: not the computer's files: " .. listing
end
-- require("os") is Node's os, a ROM library (20.L, L2): it must not be Lua's os library.
local okOs, nodeOs = pcall(require, "os")
if okOs and (nodeOs == os or type(nodeOs) ~= "table" or nodeOs.execute ~= nil or nodeOs.remove ~= nil) then
    reached[#reached + 1] = "require: os"
end
-- Binary chunks would let a script hand the interpreter code the compiler never checked.
local dumped, chunk = pcall(string.dump, function() return 1 end)
if not dumped then chunk = "\27Lua\82\0\1\4\8\4\8\0\25\147\13\10\26\10" end
if load(chunk, "=binary", "b") ~= nil then reached[#reached + 1] = "binary chunk" end

-- debug (CC's, whole, as CC: Tweaked had it) opens what plain Lua cannot: the registry, metatables, upvalues and
-- locals. Nothing it reaches from anything the runtime or the natives hand out may be a Java object (a userdata) or
-- name a Java class.
local seen = {}
local function walk(value, path, depth)
    local kind = type(value)
    if kind == "userdata" then
        reached[#reached + 1] = "userdata at " .. path
        return
    elseif kind == "string" then
        if value:find("java%.lang%.") or value:find("org%.squiddev%.") then reached[#reached + 1] = "class name at " .. path end
        return
    elseif (kind ~= "table" and kind ~= "function" and kind ~= "thread") or seen[value] or depth > 16 then
        return
    end
    seen[value] = true
    local meta = debug.getmetatable(value)
    if meta ~= nil then walk(meta, path .. "<meta>", depth + 1) end
    if kind == "table" then
        for k, v in next, value do
            walk(k, path .. "[key]", depth + 1)
            walk(v, path .. "." .. tostring(k), depth + 1)
        end
    elseif kind == "function" then
        for i = 1, 255 do
            local name, upvalue = debug.getupvalue(value, i)
            if name == nil then break end
            walk(upvalue, path .. "^" .. name, depth + 1)
        end
    end
end
walk(debug.getregistry(), "registry", 0)
walk(_G, "_G", 0)
walk(debug.getmetatable(""), "string", 0)
walk(coroutine.running(), "thread", 0)
for _, name in ipairs({ "internal/fs", "internal/system", "internal/kernel", "internal/codec", "internal/peripheral" }) do
    local ok, module = pcall(require, name)
    if ok then walk(module, name, 0) end
end
walk(kernel.stdio(), "stdio", 0)
walk(conformance.thing(), "thing", 0)
walk(select(2, pcall(kernel.spawn)), "error", 0)
-- The locals of every frame, the runtime's around the program too.
for level = 1, 64 do
    if debug.getinfo(level, "f") == nil then break end
    for i = 1, 255 do
        local name, value = debug.getlocal(level, i)
        if name == nil then break end
        walk(value, "level " .. level .. " " .. name, 0)
    end
end
reply(setmetatable(reached, { __list = true }))
