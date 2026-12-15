-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The built-in completion kinds of util.defineCommand (`complete = "file"`, …), as internal/completion.ts has them:
--- `file` (directories with a trailing "/"), `directory`, `program` (programs on PATH, or files for a path) and
--- `device` (the /dev names; the device ids come with the peripheral module, L4). Names starting with a dot only when
--- the word does or `showHidden` is set.

local fs = require("fs")

local completion = {}

local DEFAULT_PATH = "/rom/os/bin:/rom/bin:/rom/games"

local function startsWith(text, prefix)
    return string.sub(text, 1, #prefix) == prefix
end

local function absolute(cwd, path)
    if string.sub(path, 1, 1) == "/" then return path end
    return (string.gsub(cwd, "/$", "")) .. "/" .. path
end

--- The entries of a directory as `{ name, isDir }`; none when it cannot be listed.
local function entries(path)
    local list = {}
    pcall(function()
        for name, mode in fs.dir(path) do list[#list + 1] = { name = name, isDir = mode == "directory" } end
    end)
    return list
end

--- Paths starting with `partial`.
function completion.completePath(partial, ctx, directoriesOnly)
    local dirPart, base = string.match(partial, "^(.*/)([^/]*)$")
    if dirPart == nil then dirPart, base = "", partial end
    local out = {}
    for _, entry in ipairs(entries(absolute(ctx.cwd, dirPart == "" and "." or dirPart))) do
        local name = entry.name
        local hidden = startsWith(name, ".") and not startsWith(base, ".") and not ctx.showHidden
        local isDir = entry.isDir
        if startsWith(name, base) and not hidden and (isDir or not directoriesOnly) then
            out[#out + 1] = dirPart .. name .. (isDir and "/" or "")
        end
    end
    table.sort(out)
    return out
end

--- The programs on PATH (names without `.js` / `.lua`).
function completion.programNames()
    local seen, out = {}, {}
    for dir in string.gmatch(process.env.PATH or DEFAULT_PATH, "[^:]+") do
        for _, entry in ipairs(entries(dir)) do
            if not startsWith(entry.name, ".") and not entry:isDirectory() then
                local name = string.gsub(string.gsub(entry.name, "%.js$", ""), "%.lua$", "")
                if not seen[name] then
                    seen[name] = true
                    out[#out + 1] = name
                end
            end
        end
    end
    table.sort(out)
    return out
end

local function completeDevice(partial)
    local out = {}
    for _, entry in ipairs(entries("/dev")) do
        local name = "/dev/" .. entry.name
        if entry:isCharacterDevice() and startsWith(name, partial) then out[#out + 1] = name end
    end
    table.sort(out)
    return out
end

--- The candidates of a built-in kind.
function completion.completeKind(kind, partial, ctx)
    if kind == "file" then return completion.completePath(partial, ctx) end
    if kind == "directory" then return completion.completePath(partial, ctx, true) end
    if kind == "program" then
        if string.find(partial, "/", 1, true) then return completion.completePath(partial, ctx) end
        local out = {}
        for _, name in ipairs(completion.programNames()) do
            if startsWith(name, partial) then out[#out + 1] = name end
        end
        return out
    end
    if kind == "device" then return completeDevice(partial) end
    return {}
end

return completion
