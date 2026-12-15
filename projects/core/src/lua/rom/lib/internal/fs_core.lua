-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- What `fs` and `fs/async` share: the file system in LuaFileSystem's form (`attributes`, `dir`, `mkdir`, `rmdir`,
--- `touch`, `currentdir`, `chdir`) with Penlight's helpers (`readFile`, `writeFile`, `exists`, `isFile`, `isDir`, …)
--- over the native `internal/fs`. A failure a program must expect (`ENOENT`, `EEXIST`, `EROFS`, …) gives `nil, err`;
--- a misuse raises. A flavour says how a native call waits: `fs` blocks the process, `fs/async` waits in the task.

local native = require("internal/fs")
local loop = require("internal/loop")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")

local M = {}

local pack, unpack = table.pack, table.unpack

--- Call the native `fn(…)` and block: true and its results, or false and its error.
M.blocking = function(fn, ...) return pcall(fn, ...) end

--- Call the native `fn(…)` and wait in the task (other tasks run meanwhile).
M.tasks = function(fn, ...)
    local result = pack(async.await(1, loop.call, fn, ...))
    if result[1] ~= nil then return false, result[1] end
    return true, unpack(result, 2, result.n)
end

--- What `attributes` fills in, in LuaFileSystem's order.
M.FIELDS = {
    "dev", "ino", "mode", "nlink", "uid", "gid", "rdev", "access", "modification", "change", "size", "permissions",
    "blocks", "blksize",
}

-- The file type is the mode's top four bits (S_IFDIR, S_IFCHR), the permissions its low nine.
local TYPE_SHIFT, TYPE_DIRECTORY, TYPE_CHAR_DEVICE = 4096, 4, 2
local floor = math.floor

local function modeName(mode)
    local kind = floor(mode / TYPE_SHIFT) % 16
    if kind == TYPE_DIRECTORY then return "directory" end
    if kind == TYPE_CHAR_DEVICE then return "char device" end
    return "file"
end

local function permissions(mode)
    local letters, text = "rwx", {}
    for bit = 8, 0, -1 do
        local i = (8 - bit) % 3 + 1
        text[#text + 1] = floor(mode / 2 ^ bit) % 2 == 1 and letters:sub(i, i) or "-"
    end
    return table.concat(text)
end

--- LuaFileSystem's attributes of native stats: times in seconds, as `os.time`.
function M.attributesOf(stats)
    return {
        dev = stats.dev, ino = stats.ino, mode = modeName(stats.mode), nlink = stats.nlink, uid = stats.uid,
        gid = stats.gid, rdev = stats.rdev, access = floor(stats.atimeMs / 1000),
        modification = floor(stats.mtimeMs / 1000), change = floor(stats.ctimeMs / 1000), size = stats.size, permissions = permissions(stats.mode),
        blocks = stats.blocks, blksize = stats.blksize,
    }
end

--- An absolute path: a relative one is taken from the process's working directory.
function M.absolute(path)
    if path:sub(1, 1) == "/" then return path end
    return process.cwd() .. "/" .. path
end

local function optionsTable(options)
    if options == nil then return {} end
    validators.validateTable(options, "options")
    return options
end

local function flag(options, name)
    local value = options[name]
    if value == nil then return false end
    validators.validateBoolean(value, "options." .. name)
    return value
end

--- The module of a flavour (`M.blocking` or `M.tasks`).
function M.new(invoke)
    local fs = {}

    --- The results of the native `fn(…)`, `nil, err` for a system error, or the misuse raised.
    local function call(fn, ...)
        local result = pack(invoke(fn, ...))
        if result[1] then return true, unpack(result, 2, result.n) end
        if errors.isSystemError(result[2]) then return false, result[2] end
        errors.raise(result[2])
    end

    local function value(fn, ...)
        local result = pack(call(fn, ...))
        if not result[1] then return nil, result[2] end
        return unpack(result, 2, result.n)
    end

    local function done(fn, ...)
        local ok, err = call(fn, ...)
        if not ok then return nil, err end
        return true
    end

    local function stats(path)
        local ok, found = call(native.stat, path, { throwIfNoEntry = false })
        if ok then return found end
        return nil
    end

    function fs.attributes(path, field)
        validators.validateString(path, "path")
        if field ~= nil then validators.validateOneOf(field, "field", M.FIELDS) end
        local ok, found = call(native.stat, M.absolute(path))
        if not ok then return nil, found end
        local attributes = M.attributesOf(found)
        if field ~= nil then return attributes[field] end
        return attributes
    end

    function fs.dir(path, options)
        validators.validateString(path, "path")
        local recursive = flag(optionsTable(options), "recursive")
        local ok, root = call(native.realpath, M.absolute(path))
        if not ok then errors.raise(root) end
        local entries
        ok, entries = call(native.readdir, root, { withFileTypes = true, recursive = recursive })
        if not ok then errors.raise(entries) end
        local i = 0
        return function()
            i = i + 1
            local entry = entries[i]
            if entry == nil then return nil end
            local mode = entry:isDirectory() and "directory" or entry:isCharacterDevice() and "char device" or "file"
            -- An entry of a subdirectory is named by its path from the listed directory.
            local name = entry.name
            if entry.parentPath ~= root then
                local base = root == "/" and "" or root
                name = entry.parentPath:sub(#base + 2) .. "/" .. name
            end
            return name, mode
        end
    end

    function fs.mkdir(path, options)
        validators.validateString(path, "path")
        local recursive = flag(optionsTable(options), "recursive")
        return done(native.mkdir, M.absolute(path), { recursive = recursive })
    end

    function fs.rmdir(path)
        validators.validateString(path, "path")
        return done(native.rmdir, M.absolute(path))
    end

    function fs.remove(path, options)
        validators.validateString(path, "path")
        options = optionsTable(options)
        local recursive, force = flag(options, "recursive"), flag(options, "force")
        path = M.absolute(path)
        if not recursive then
            -- As C's remove: a file, or an empty directory.
            local found = stats(path)
            if found ~= nil and found:isDirectory() then return done(native.rmdir, path) end
        end
        return done(native.rm, path, { recursive = recursive, force = force })
    end

    function fs.rename(oldPath, newPath)
        validators.validateString(oldPath, "oldPath")
        validators.validateString(newPath, "newPath")
        return done(native.rename, M.absolute(oldPath), M.absolute(newPath))
    end

    function fs.copy(src, dest, options)
        validators.validateString(src, "src")
        validators.validateString(dest, "dest")
        options = optionsTable(options)
        return done(native.cp, M.absolute(src), M.absolute(dest), {
            recursive = flag(options, "recursive"),
            force = options.force == nil and true or flag(options, "force"),
            errorOnExist = flag(options, "errorOnExist"),
        })
    end

    function fs.touch(path)
        validators.validateString(path, "path")
        path = M.absolute(path)
        local found = stats(path)
        if found == nil then return done(native.appendFile, path, "") end
        if found:isDirectory() then return true end
        -- There is no utimes: writing the same contents again moves the modification time.
        local content, err = value(native.readFile, path)
        if content == nil then return nil, err end
        return done(native.writeFile, path, content)
    end

    function fs.currentdir()
        return process.cwd()
    end

    function fs.chdir(path)
        validators.validateString(path, "path")
        local ok, err = pcall(process.chdir, path)
        if ok then return true end
        if errors.isSystemError(err) then return nil, err end
        errors.raise(err)
    end

    function fs.readFile(path)
        validators.validateString(path, "path")
        return value(native.readFile, M.absolute(path))
    end

    function fs.writeFile(path, data)
        validators.validateString(path, "path")
        validators.validateString(data, "data")
        return done(native.writeFile, M.absolute(path), data)
    end

    function fs.appendFile(path, data)
        validators.validateString(path, "path")
        validators.validateString(data, "data")
        return done(native.appendFile, M.absolute(path), data)
    end

    function fs.exists(path)
        validators.validateString(path, "path")
        return native.exists(M.absolute(path))
    end

    function fs.isFile(path)
        validators.validateString(path, "path")
        local found = stats(M.absolute(path))
        return found ~= nil and not found:isDirectory()
    end

    function fs.isDir(path)
        validators.validateString(path, "path")
        local found = stats(M.absolute(path))
        return found ~= nil and found:isDirectory()
    end

    function fs.realpath(path)
        validators.validateString(path, "path")
        return value(native.realpath, M.absolute(path))
    end

    function fs.getDrive(path)
        validators.validateString(path, "path")
        return value(native.getDrive, M.absolute(path))
    end

    function fs.getCapacity(path)
        validators.validateString(path, "path")
        return value(native.getCapacity, M.absolute(path))
    end

    function fs.getFreeSpace(path)
        validators.validateString(path, "path")
        return value(native.getFreeSpace, M.absolute(path))
    end

    function fs.isReadOnly(path)
        validators.validateString(path, "path")
        return native.isReadOnly(M.absolute(path))
    end

    return fs
end

return M
