-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CraftOS's machine layer (Phase 20.2): what CC's bios.lua expects from Java (fs, term, os, redstone, peripheral), as
-- Lua over our native modules, and then the bios itself. `craftos` runs this file as a Lua process:
--   boot.lua               the CraftOS shell
--   boot.lua -s <script> … the script in CraftOS, then the process ends with its outcome
--   boot.lua --console     the CraftOS shell as the first console's session (console.shell, 20.8)
-- It invents no rights: whatever was native in CC goes through a native module, whose checks in Java apply to this
-- process. Shutting down ends the process (CC's bios shuts down when its shell exits: back to bash); rebooting does
-- too, but reboots the computer as the console's session, which then comes back into CraftOS.

local args = table.pack(...)
local script
local consoleSession = args[1] == "--console"
if args[1] == "-s" then
    if args[2] == nil then
        io.write("craftos: -s needs a script\n")
        os.exit(2)
    end
    script = { path = args[2], args = table.pack(table.unpack(args, 3, args.n)) }
end
local native = {
    fs = require("internal/fs"),
    system = require("internal/system"),
    redstone = require("internal/redstone"),
    peripheral = require("internal/peripheral"),
    kernel = require("internal/kernel"),
}
if script then
    -- The script's directory is the process's: relative paths resolve as they would from bash.
    local info = native.kernel.startInfo()
    script.dir = info and info.cwd or "/"
end
local exit, write = os.exit, io.write
local streams = native.kernel.stdio()

-- ── CC's event queue, over our loop ───────────────────────────────────────────────
-- Every native event, CC's timers (as ref'd timers of the loop) and the events the process queues itself go into one
-- queue, in the order the loop delivers them. The main task waits for the next one (holding the process alive).

local events, loop, async = require("internal/events"), require("internal/loop"), require("internal/async")
local queue, queueFirst, queueLast = {}, 1, 0
local wakeMain

local function hostQueue(...)
    queueLast = queueLast + 1
    queue[queueLast] = table.pack(...)
    if wakeMain then
        local wake = wakeMain
        wakeMain = nil
        wake()
    end
end

--- The next event of the queue: the main task waits for one, kept alive by a handle meanwhile.
local function hostPull()
    if queueFirst > queueLast then
        local handle = loop.handle()
        async.await(function(callback) wakeMain = callback end)
        loop.handleClose(handle)
    end
    local event = queue[queueFirst]
    queue[queueFirst] = nil
    queueFirst = queueFirst + 1
    return table.unpack(event, 1, event.n)
end

-- Native events whose form differs from CC's, by name: the filter queues CC's event (or none).
local nativeEvents = {}
events.listenAll(function(name, ...)
    local filter = nativeEvents[name]
    if filter then return filter(...) end
    hostQueue(name, ...)
end)

local function hostStartTimer(seconds)
    if type(seconds) ~= "number" then error("bad argument #1 (number expected, got " .. type(seconds) .. ")", 2) end
    local id
    -- A tick is 50 ms; a timer fires at the earliest on the next one.
    id = loop.schedule(function() hostQueue("timer", id) end, math.max(1, math.ceil(seconds * 20)), false, true, 0)
    return id
end

-- The computer's own timer events (Environment's, started by other processes) are not CraftOS's: its timers are
-- the process's own (loop.schedule), and the computer's ids would match theirs (a sleep ending early).
nativeEvents.timer = function() end

local function hostCancelTimer(id)
    if type(id) ~= "number" then error("bad argument #1 (number expected, got " .. type(id) .. ")", 2) end
    loop.cancel(id)
end

--- Where CraftOS's own ROM is: `rom/…` in CraftOS.
local ROM = "/rom/craftos/rom"

--- A native error as the plain string CC programs get (they match on it). CC's argument errors do not name the
--- function and count the method's own arguments (`peripheral.call(side, method, x)`: x is #1):
--- `bad argument #1 (string expected, got nil)`.
local function message(e)
    local text = type(e) == "table" and tostring(e.message or e) or tostring(e)
    local number = type(e) == "table" and type(e.argument) == "number" and "#" .. (e.argument + 1) or "%1"
    return (text:gsub("^bad argument (#%d+) to '[^']*' %(", "bad argument " .. number .. " ("))
end

--- Call a native, with its failure as CC's error string at `level`.
local function call(level, f, ...)
    local result = table.pack(pcall(f, ...))
    if not result[1] then error(message(result[2]), level + 1) end
    return table.unpack(result, 2, result.n)
end

local ccResults

--- A native function as CC's: errors as strings at the caller, the handles it returns with such methods too.
local function ccFunction(f)
    return function(...) return ccResults(call(2, f, ...)) end
end

--- A handle a native returned (a table with methods) as CC's: its methods wrapped by ccFunction. Data tables (no
--- functions) stay as they are.
local function ccHandle(value)
    if type(value) ~= "table" then return value end
    local functions = false
    for _, v in pairs(value) do
        if type(v) == "function" then functions = true break end
    end
    if not functions then return value end
    local handle = {}
    for k, v in pairs(value) do handle[k] = type(v) == "function" and ccFunction(v) or v end
    return handle
end

function ccResults(...)
    local results = table.pack(...)
    for i = 1, results.n do results[i] = ccHandle(results[i]) end
    return table.unpack(results, 1, results.n)
end

-- ── fs ──────────────────────────────────────────────────────────────────────────

local fs = {}

local function split(path)
    local parts = {}
    for part in string.gmatch(path, "[^/\\]+") do
        if part == ".." then
            if #parts > 0 and parts[#parts] ~= ".." then parts[#parts] = nil else parts[#parts + 1] = ".." end
        elseif part ~= "." then
            parts[#parts + 1] = part
        end
    end
    return parts
end

--- Join paths and drop `.` and `..` as CC does: no leading slash.
function fs.combine(...)
    local all = {}
    for i = 1, select("#", ...) do
        local part = select(i, ...)
        if type(part) ~= "string" then
            error("bad argument #" .. i .. " (string expected, got " .. type(part) .. ")", 2)
        end
        all[#all + 1] = part
    end
    return table.concat(split(table.concat(all, "/")), "/")
end

function fs.getName(path)
    local parts = split(path)
    return parts[#parts] or "root"
end

function fs.getDir(path)
    local parts = split(path)
    if #parts == 0 then return ".." end
    parts[#parts] = nil
    return table.concat(parts, "/")
end

--- The path on the computer: `rom/…` is CraftOS's ROM; the rest is the computer's own file system.
local function real(path)
    local parts = split(path)
    if parts[1] == ".." then error("/" .. table.concat(parts, "/") .. ": Invalid Path", 3) end
    if parts[1] == "rom" then return ROM .. (#parts > 1 and "/" .. table.concat(parts, "/", 2) or "") end
    return "/" .. table.concat(parts, "/")
end

local S_IFMT, S_IFDIR = 0xF000, 0x4000

local function stat(path)
    local ok, info = pcall(native.fs.stat, real(path), { throwIfNoEntry = false })
    if ok then return info end
    return nil
end

local function isDir(info)
    return info ~= nil and bit32.band(info.mode, S_IFMT) == S_IFDIR
end

function fs.exists(path) return stat(path) ~= nil end
function fs.isDir(path) return isDir(stat(path)) end

function fs.isReadOnly(path)
    local parts = split(path)
    if parts[1] == "rom" then return true end
    local ok, result = pcall(native.fs.isReadOnly, real(path))
    return ok and result or false
end

function fs.list(path)
    local info = stat(path)
    if not isDir(info) then error("/" .. fs.combine(path) .. ": Not a directory", 2) end
    local names = call(1, native.fs.readdir, real(path))
    table.sort(names)
    return names
end

function fs.getSize(path)
    local info = stat(path)
    if info == nil then error("/" .. fs.combine(path) .. ": No such file", 2) end
    return isDir(info) and 0 or info.size
end

function fs.attributes(path)
    local info = stat(path)
    if info == nil then error("/" .. fs.combine(path) .. ": No such file", 2) end
    return {
        size = isDir(info) and 0 or info.size, isDir = isDir(info), isReadOnly = fs.isReadOnly(path),
        created = info.birthtimeMs, modified = info.mtimeMs, modification = info.mtimeMs,
    }
end

function fs.getDrive(path)
    if fs.combine(path):match("^rom/?") or fs.combine(path) == "rom" then return "rom" end
    if not fs.exists(path) then return nil end
    return call(1, native.fs.getDrive, real(path))
end

function fs.getFreeSpace(path)
    if split(path)[1] == "rom" then return 0 end
    return call(1, native.fs.getFreeSpace, real(path))
end

function fs.getCapacity(path)
    if split(path)[1] == "rom" then return nil end
    return call(1, native.fs.getCapacity, real(path))
end

local function writable(path)
    if fs.isReadOnly(path) then error("/" .. fs.combine(path) .. ": Access denied", 3) end
end

function fs.makeDir(path)
    writable(path)
    call(1, native.fs.mkdir, real(path), { recursive = true })
end

function fs.delete(path)
    writable(path)
    call(1, native.fs.rm, real(path), { recursive = true, force = true })
end

function fs.move(from, to)
    writable(from)
    writable(to)
    if fs.exists(to) then error("/" .. fs.combine(to) .. ": File exists", 2) end
    call(1, native.fs.rename, real(from), real(to))
end

function fs.copy(from, to)
    writable(to)
    if fs.exists(to) then error("/" .. fs.combine(to) .. ": File exists", 2) end
    call(1, native.fs.cp, real(from), real(to), { recursive = true })
end

-- CC's handles over whole-file reads and writes: a read handle holds the file's bytes, a write handle what is
-- written until it is flushed or closed.
local function readHandle(content, binary)
    local position, open = 1, true
    local handle = {}
    local function check() if not open then error("attempt to use a closed file", 3) end end
    function handle.read(count)
        check()
        if position > #content then return nil end
        if count == nil then
            local byte = content:sub(position, position)
            position = position + 1
            return binary and byte:byte() or byte
        end
        local text = content:sub(position, position + count - 1)
        position = position + count
        return text
    end
    function handle.readLine(withTrailing)
        check()
        if position > #content then return nil end
        local stop = content:find("\n", position, true)
        local line
        if stop then
            line = content:sub(position, withTrailing and stop or stop - 1)
            position = stop + 1
        else
            line = content:sub(position)
            position = #content + 1
        end
        return (line:gsub("\r$", ""))
    end
    function handle.readAll()
        check()
        local rest = content:sub(position)
        position = #content + 1
        return rest
    end
    function handle.seek(whence, offset)
        check()
        whence, offset = whence or "cur", offset or 0
        local base = whence == "set" and 0 or whence == "end" and #content or position - 1
        position = math.max(0, base + offset) + 1
        return position - 1
    end
    function handle.close()
        check()
        open = false
    end
    return handle
end

local function writeHandle(path, append, binary)
    local buffer, open = {}, true
    local handle = {}
    local function check() if not open then error("attempt to use a closed file", 3) end end
    function handle.write(value)
        check()
        if binary and type(value) == "number" then value = string.char(value) end
        buffer[#buffer + 1] = tostring(value)
    end
    function handle.writeLine(value)
        check()
        buffer[#buffer + 1] = tostring(value) .. "\n"
    end
    function handle.flush()
        check()
        local data = table.concat(buffer)
        buffer = {}
        if append then
            call(2, native.fs.appendFile, path, data)
        else
            call(2, native.fs.writeFile, path, data)
            append = true
        end
    end
    function handle.close()
        handle.flush()
        open = false
    end
    return handle
end

function fs.open(path, mode)
    if type(path) ~= "string" then error("bad argument #1 (string expected, got " .. type(path) .. ")", 2) end
    if type(mode) ~= "string" then error("bad argument #2 (string expected, got " .. type(mode) .. ")", 2) end
    local binary = mode:sub(2, 2) == "b"
    local kind = mode:sub(1, 1)
    local ok, where = pcall(real, path)
    if not ok then return nil, message(where) end
    local name = "/" .. fs.combine(path)
    if kind == "r" then
        local info = stat(path)
        if info == nil then return nil, name .. ": No such file" end
        if isDir(info) then return nil, name .. ": Not a file" end
        local read, content = pcall(native.fs.readFile, where)
        if not read then return nil, name .. ": " .. message(content) end
        return readHandle(content, binary)
    elseif kind == "w" or kind == "a" then
        if fs.isReadOnly(path) then return nil, name .. ": Access denied" end
        if isDir(stat(path)) then return nil, name .. ": Cannot write to directory" end
        if kind == "w" then
            local made, err = pcall(native.fs.writeFile, where, "")
            if not made then return nil, name .. ": " .. message(err) end
        end
        return writeHandle(where, true, binary)
    end
    error("Unsupported mode", 2)
end

-- ── term (CC's native terminal over a TTY: drawn with CSI sequences and the cc-blit sequence) ─────────────────
-- A terminal keeps its cursor, colours and palette itself and clips as CC's does: text outside the screen is not
-- drawn, the cursor still moves. Each draw places the real cursor first, so other output on the same TTY does not
-- shift it. The shell owns the screen (craftos switches to the alternate screen). A script (-s) writes below what is
-- already there: its row on the screen is not known, so it starts on the bottom row and moves relatively; a new line
-- is a line feed, which scrolls only once the real cursor reaches the bottom. Into a pipe or a file (plain), only the
-- text and its line breaks are written.

local ESC = "\27"
local HEX = "0123456789abcdef"
local DEFAULT_PALETTE = {
    0xF0F0F0, 0xF2B233, 0xE57FD8, 0x99B2F2, 0xDEDE6C, 0x7FCC19, 0xF2B2CC, 0x4C4C4C,
    0x999999, 0x4C99B2, 0xB266E5, 0x3366CC, 0x7F664C, 0x57A64E, 0xCC4C4C, 0x111111,
}

local function index(colour, n)
    if type(colour) ~= "number" then error("bad argument #" .. n .. " (number expected, got " .. type(colour) .. ")", 3) end
    local i = math.floor(math.log(colour, 2) + 0.5)
    if i < 0 or i > 15 then error("Colour out of range", 3) end
    return i
end

local function rgbOf(rgb)
    return bit32.rshift(rgb, 16) / 255, bit32.band(bit32.rshift(rgb, 8), 0xFF) / 255, bit32.band(rgb, 0xFF) / 255
end

--- CC's characters as the TTY reads them: a byte is one glyph (128–255 as U+0080–U+00FF in UTF-8, which the TTY reads),
--- except ESC, which would end the blit sequence.
local function glyphs(text)
    return (text:gsub("[\27\128-\255]", function(c)
        local b = c:byte()
        if b == 27 then return "?" end
        return string.char(0xC0 + bit32.rshift(b, 6), 0x80 + bit32.band(b, 0x3F))
    end))
end

--- OSC 4 for CC colour `i`: the TTY's colour index is 15 - i (white is bright white, 15).
local function paletteSequence(i, rgb)
    return ESC .. "]4;" .. (15 - i) .. ";#" .. string.format("%06x", rgb) .. ESC .. "\\"
end

--- A CC native terminal writing with `out` onto `tty` (nil: no TTY, a 51 × 19 screen), and a function that gives the
--- TTY its palette back as it was before the terminal changed it. `options.plain`: only the text and line breaks (a
--- pipe or a file); `options.relative`: the real cursor's row is not known, it starts on the bottom row and moves
--- relatively.
local function newTerminal(out, tty, options)
    local plain, relative = options.plain, options.relative
    local cursorX, cursorY, blink = 1, 1, false
    local textColour, backgroundColour = 0, 15
    -- What the TTY shows (a virtual TTY has no colours of its own: CC's defaults), and what it showed before the
    -- first change.
    local palette, saved = {}, nil
    for i, rgb in ipairs(DEFAULT_PALETTE) do
        palette[i] = (not plain and tty and tty.getPaletteColor(16 - i)) or rgb
    end
    -- The real cursor's row in relative mode, and whether the real cursor is shown.
    local realY, shown = 1, false

    local term = {}

    function term.getSize()
        if tty then
            local size = tty.getSize()
            return size.columns, size.rows
        end
        return 51, 19
    end

    local function onScreen(y)
        local _, rows = term.getSize()
        return y >= 1 and y <= rows
    end

    local function moveTo(x, y)
        if relative then
            local dy = y - realY
            local move = dy < 0 and ESC .. "[" .. -dy .. "A" or dy > 0 and ESC .. "[" .. dy .. "B" or ""
            realY = y
            return move .. ESC .. "[" .. x .. "G"
        end
        return ESC .. "[" .. y .. ";" .. x .. "H"
    end

    -- The real cursor at the terminal's, shown only when it blinks and is on the screen.
    local function placeCursor()
        local columns = term.getSize()
        local show = blink and onScreen(cursorY) and cursorX >= 1 and cursorX <= columns
        local sequence = ""
        if show or relative then
            if onScreen(cursorY) then sequence = moveTo(math.min(math.max(cursorX, 1), columns), cursorY) end
        end
        if show ~= shown then sequence = sequence .. ESC .. (show and "[?25h" or "[?25l") end
        shown = show
        if sequence ~= "" then out(sequence) end
    end

    local function sgr() return ESC .. "[38;6;" .. textColour .. ";48;6;" .. backgroundColour .. "m" end

    --- Draw at the cursor what lies on the screen, and move the cursor behind the whole text.
    local function draw(text, fg, bg)
        local x, length = cursorX, #text
        cursorX = cursorX + length
        if plain then return out(text) end
        local columns = term.getSize()
        local first, last = math.max(1, 2 - x), math.min(length, columns - x + 1)
        if not onScreen(cursorY) or first > last then return placeCursor() end
        out(moveTo(x + first - 1, cursorY) .. ESC .. "Pcc-blit;" .. fg:sub(first, last) .. ";" .. bg:sub(first, last)
            .. ";" .. glyphs(text:sub(first, last)) .. ESC .. "\\")
        placeCursor()
    end

    function term.write(text)
        text = tostring(text)
        local digit = HEX:sub(textColour + 1, textColour + 1)
        local back = HEX:sub(backgroundColour + 1, backgroundColour + 1)
        draw(text, digit:rep(#text), back:rep(#text))
    end

    function term.blit(text, fg, bg)
        if type(text) ~= "string" then error("bad argument #1 (string expected, got " .. type(text) .. ")", 2) end
        if type(fg) ~= "string" then error("bad argument #2 (string expected, got " .. type(fg) .. ")", 2) end
        if type(bg) ~= "string" then error("bad argument #3 (string expected, got " .. type(bg) .. ")", 2) end
        if #fg ~= #text or #bg ~= #text then error("Arguments must be the same length", 2) end
        draw(text, fg:lower(), bg:lower())
    end

    function term.setCursorPos(x, y)
        if type(x) ~= "number" then error("bad argument #1 (number expected, got " .. type(x) .. ")", 2) end
        if type(y) ~= "number" then error("bad argument #2 (number expected, got " .. type(y) .. ")", 2) end
        x, y = math.floor(x), math.floor(y)
        if plain then
            if y > cursorY then out(("\n"):rep(y - cursorY)) end
            cursorX, cursorY = x, y
            return
        end
        cursorX, cursorY = x, y
        placeCursor()
    end

    function term.getCursorPos() return cursorX, cursorY end

    function term.setCursorBlink(on)
        blink = on and true or false
        if not plain then placeCursor() end
    end

    function term.getCursorBlink() return blink end

    function term.clear() if not plain then out(sgr() .. ESC .. "[2J") placeCursor() end end

    function term.clearLine()
        if plain or not onScreen(cursorY) then return end
        out(moveTo(1, cursorY) .. sgr() .. ESC .. "[2K")
        placeCursor()
    end

    function term.scroll(n)
        if type(n) ~= "number" then error("bad argument #1 (number expected, got " .. type(n) .. ")", 2) end
        n = math.floor(n)
        if plain then
            if n > 0 then out(("\n"):rep(n)) end
        elseif relative and n > 0 then
            -- Line feeds on the bottom row scroll the screen.
            local _, rows = term.getSize()
            out(moveTo(1, rows) .. sgr() .. ("\n"):rep(n))
        elseif n > 0 then
            out(sgr() .. ESC .. "[" .. n .. "S")
        elseif n < 0 then
            out(sgr() .. ESC .. "[" .. -n .. "T")
        end
        if not plain then placeCursor() end
    end

    function term.isColour() return not plain and tty ~= nil and tty.isColor() end

    function term.setTextColour(colour)
        textColour = index(colour, 1)
    end

    function term.setBackgroundColour(colour)
        backgroundColour = index(colour, 1)
    end

    function term.getTextColour() return 2 ^ textColour end
    function term.getBackgroundColour() return 2 ^ backgroundColour end

    function term.getPaletteColour(colour)
        return rgbOf(palette[index(colour, 1) + 1])
    end

    function term.setPaletteColour(colour, r, g, b)
        local i = index(colour, 1)
        if type(r) ~= "number" then error("bad argument #2 (number expected, got " .. type(r) .. ")", 2) end
        local rgb
        if g == nil and b == nil then
            rgb = bit32.band(math.floor(r), 0xFFFFFF)
        else
            if type(g) ~= "number" then error("bad argument #3 (number expected, got " .. type(g) .. ")", 2) end
            if type(b) ~= "number" then error("bad argument #4 (number expected, got " .. type(b) .. ")", 2) end
            local function channel(v) return math.max(0, math.min(255, math.floor(v * 255))) end
            rgb = channel(r) * 0x10000 + channel(g) * 0x100 + channel(b)
        end
        if plain then
            palette[i + 1] = rgb
            return
        end
        if saved == nil then
            saved = {}
            for k, value in ipairs(palette) do saved[k] = value end
        end
        palette[i + 1] = rgb
        out(paletteSequence(i, rgb))
    end

    function term.nativePaletteColour(colour)
        return rgbOf(DEFAULT_PALETTE[index(colour, 1) + 1])
    end

    if relative then
        local column = not plain and tty and tty.getCursorColumn()
        local _, rows = term.getSize()
        cursorX, cursorY, realY = (column or 0) + 1, rows, rows
    end

    term.isColor, term.setTextColor, term.setBackgroundColor = term.isColour, term.setTextColour, term.setBackgroundColour
    term.getTextColor, term.getBackgroundColor = term.getTextColour, term.getBackgroundColour
    term.getPaletteColor, term.setPaletteColor = term.getPaletteColour, term.setPaletteColour
    term.nativePaletteColor = term.nativePaletteColour

    local function restorePalette()
        if saved == nil then return end
        local sequence = {}
        for k, value in ipairs(saved) do
            palette[k] = value
            sequence[k] = paletteSequence(k - 1, value)
        end
        saved = nil
        out(table.concat(sequence))
    end
    return term, restorePalette
end

local tty = streams.tty
local plain = streams.stdout.tty == nil
local term, restoreConsole = newTerminal(write, tty, { plain = plain, relative = script ~= nil or plain })

-- ── os ──────────────────────────────────────────────────────────────────────────

local system = native.system

function os.getComputerID() return system.getComputerID() end
function os.getComputerLabel() return system.getComputerLabel() end
function os.setComputerLabel(label) call(1, system.setComputerLabel, label) end
os.computerID, os.computerLabel = os.getComputerID, os.getComputerLabel

-- Events queued by the process itself go to its own queue only, as on a CC computer.
os.queueEvent = hostQueue
os.startTimer, os.cancelTimer = hostStartTimer, hostCancelTimer
function os.setAlarm(time) return call(1, system.setAlarm, time) end
function os.cancelAlarm(id) system.cancelAlarm(id) end
function os.clock() return system.clock() end
function os.time(locale) return call(1, system.time, locale) end
function os.day(locale) return call(1, system.day, locale) end
function os.epoch(locale) return call(1, system.epoch, locale) end

--- What CraftOS's bios ends with (20.2): the process ends, with the outcome of a script run with -s.
local exitCode = 0
local stdin = streams.stdin.pipe or (streams.stdin.tty and streams.stdin.tty.getStdin())

--- End the process, giving the terminal back as it was.
local raw = false
local restoreTerminal
-- The monitors CraftOS drew on (CC's monitor methods), by device id: their terminals and palette restores.
local monitors = {}

--- Give every TTY CraftOS changed its palette back.
local function restorePalette()
    restoreConsole()
    for _, monitor in pairs(monitors) do monitor.restore() end
end

-- What else finish() gives back (a function each).
local finishHooks = {}

local function finish(code)
    for _, hook in ipairs(finishHooks) do pcall(hook) end
    restorePalette()
    if restoreTerminal then restoreTerminal() end
    if not plain then write(ESC .. "[0m" .. ESC .. "[?25h") end
    exit(code)
end
function os.shutdown() finish(exitCode) end
function os.reboot()
    -- The computer reboots once this tick is over; the process gives the terminal back meanwhile.
    if consoleSession then native.system.reboot() end
    finish(exitCode)
end

-- ── redstone: CC's API over internal/redstone ──────────────────────────────────────
-- Sides as CC's enum argument (any case), analog values truncated and checked as CC does, bundled cables as bit masks
-- (bit i is dye i: white 1 … black 32768) where ours are tables keyed by dye.

local nativeRedstone = native.redstone
local REDSTONE_SIDES = nativeRedstone.getSides()
local isSide = {}
for _, side in ipairs(REDSTONE_SIDES) do isSide[side] = true end

--- A side argument, with CC's errors at the API's caller.
local function sideArg(value)
    if type(value) ~= "string" then error("bad argument #1 (string expected, got " .. type(value) .. ")", 3) end
    local side = value:lower()
    if not isSide[side] then error("bad argument #1 (unknown option " .. value .. ")", 3) end
    return side
end

--- A number argument as CC's getInt reads it: truncated towards zero.
local function intArg(n, value)
    if type(value) ~= "number" then error("bad argument #" .. n .. " (number expected, got " .. type(value) .. ")", 3) end
    return value >= 0 and math.floor(value) or math.ceil(value)
end

--- Our channel states (keyed by dye) as CC's bit mask.
local function bundledMask(states)
    local mask = 0
    for channel, on in pairs(states) do
        if on then mask = bit32.bor(mask, bit32.lshift(1, tonumber(channel))) end
    end
    return mask
end

--- CC's redstone methods over `invoke(method, …)`: the computer's own (internal/redstone) or a redstone relay's.
--- Called directly or as a tail call of peripheral.call, so their errors name the caller.
local function redstoneMethods(invoke)
    local api = {}
    function api.setOutput(side, on) call(2, invoke, "setOutput", sideArg(side), on) end
    function api.getOutput(side) return call(2, invoke, "getOutput", sideArg(side)) end
    function api.getInput(side) return call(2, invoke, "getInput", sideArg(side)) end
    function api.setAnalogOutput(side, value)
        side, value = sideArg(side), intArg(2, value)
        if value < 0 or value > 15 then error("Expected number in range 0-15", 2) end
        call(2, invoke, "setAnalogOutput", side, value)
    end
    function api.getAnalogOutput(side) return call(2, invoke, "getAnalogOutput", sideArg(side)) end
    function api.getAnalogInput(side) return call(2, invoke, "getAnalogInput", sideArg(side)) end
    function api.setBundledOutput(side, output)
        side, output = sideArg(side), intArg(2, output)
        local states = {}
        for channel = 0, 15 do states[string.format("%d", channel)] = bit32.band(output, bit32.lshift(1, channel)) ~= 0 end
        call(2, invoke, "setBundledOutput", side, states)
    end
    function api.getBundledOutput(side) return bundledMask(call(2, invoke, "getBundledOutput", sideArg(side))) end
    function api.getBundledInput(side) return bundledMask(call(2, invoke, "getBundledInput", sideArg(side))) end
    function api.testBundledInput(side, mask)
        side, mask = sideArg(side), intArg(2, mask)
        return bit32.band(bundledMask(call(2, invoke, "getBundledInput", side)), mask) == mask
    end
    api.setAnalogueOutput, api.getAnalogueOutput = api.setAnalogOutput, api.getAnalogOutput
    api.getAnalogueInput = api.getAnalogInput
    return api
end

local redstone = redstoneMethods(function(method, ...) return nativeRedstone[method](...) end)
function redstone.getSides()
    local sides = {}
    for i, side in ipairs(REDSTONE_SIDES) do sides[i] = side end
    return sides
end

-- CC's redstone event says only that some input changed.
nativeEvents.redstone = function() hostQueue("redstone") end

-- ── peripheral: the native layer under CC's rom/apis/peripheral.lua ─────────────────────────
-- CC names a device on a side by the side and one reached through a network by its network name (here our id); a
-- wired modem is also a `peripheral_hub` listing the devices it reaches. A device of a type CC knows has exactly CC's
-- methods for it, in CC's shapes (ours, like a monitor's getTty, are not there); a device of no type CC knows shows its
-- methods as another mod's peripheral would.

local SIDES = REDSTONE_SIDES

-- Modules are devices on no side (#97); CC's upgrades are on sides. A turtle's first two modules that are devices
-- appear on "left" and "right" (20.3, Q1), in module slot order, and hide the blocks beside on those sides, as an
-- upgrade does in CC; a pocket computer's module slot 1 is CC's "back" (Q4). Further modules keep their ids; none is
-- in a hub's list. getModules waits for the server, so the sides are kept until a device comes or goes.
-- With the crafting upgrade, CC's workbench is on the first of "left" / "right" that no module takes (#97 P3, Q12): a
-- device of CraftOS's own, crafting from the inventory as CC's did (internal/craftos_turtle). Its side is looked at
-- with the modules, so a change of the upgrade shows once a device comes or goes.
local WORKBENCH = "craftos:workbench"
local nativeCarrier, sideOf, craftosTurtle
do
    local ok, turtleNative = pcall(require, "internal/turtle")
    local pocketOk, pocketNative = pcall(require, "internal/pocket")
    if ok and turtleNative then
        local TURTLE_SIDES = { "left", "right" }
        nativeCarrier = turtleNative
        sideOf = function(_, devices) return TURTLE_SIDES[devices] end
        local craftosOk, craftosNative = pcall(require, "internal/craftos_turtle")
        if craftosOk then craftosTurtle = craftosNative end
    elseif pocketOk and pocketNative then
        nativeCarrier = pocketNative
        sideOf = function(slot) return slot == 1 and "back" or nil end
    end
end

local modules
local function moduleMap()
    if modules then return modules end
    modules = { bySide = {}, side = {}, all = {} }
    local ok, list = false, nil
    if nativeCarrier then ok, list = pcall(nativeCarrier.getModules) end
    if ok then
        local devices = 0
        for _, module in ipairs(list) do
            if module.name ~= nil then
                modules.all[module.name] = true
                devices = devices + 1
                local side = sideOf(module.slot, devices)
                if side and not modules.bySide[side] then
                    modules.bySide[side], modules.side[module.name] = module.name, side
                end
            end
        end
    end
    local craftingOk, crafting = false, false
    if craftosTurtle then craftingOk, crafting = pcall(nativeCarrier.hasCrafting) end
    if craftingOk and crafting then
        for _, side in ipairs({ "left", "right" }) do
            if not modules.bySide[side] then
                modules.bySide[side], modules.side[WORKBENCH], modules.all[WORKBENCH] = WORKBENCH, side, true
                break
            end
        end
    end
    return modules
end

--- The device on a side as CC sees it: a module there, else the block beside.
local function deviceOn(side) return moduleMap().bySide[side] or native.peripheral.getDeviceOn(side) end

--- CC's name for an attached device: its side, or for one reached through a network its own name (here its id); nil
--- for a block beside that a module hides.
local function ccName(id)
    local map = moduleMap()
    if map.side[id] then return map.side[id] end
    if map.all[id] then return id end
    for _, side in ipairs(SIDES) do
        if native.peripheral.getDeviceOn(side) == id then
            if map.bySide[side] then return nil end
            return side
        end
    end
    return id
end

--- Our id of the device a CC name names: a side's device, or a network device by its id. Our other names (the id of
--- a device on a side, a UUID, a /dev path) are not CC's.
local function deviceOf(name)
    if type(name) ~= "string" then return nil end
    if isSide[name] then return deviceOn(name) end
    if native.peripheral.resolve(name) ~= name or ccName(name) ~= name then return nil end
    return name
end

local function nativeTypes(id)
    if id == WORKBENCH then return { "workbench" } end
    return native.peripheral.getType(id) or {}
end

--- Whether a device is a wired modem, which CC also shows as a peripheral_hub.
local function isHub(id)
    for _, kind in ipairs(nativeTypes(id)) do
        if kind == "modem" then return native.peripheral.call(id, "isWireless") == false end
    end
    return false
end

--- A device's types as CC shows them.
local function typesOf(id)
    local types = nativeTypes(id)
    if isHub(id) then types[#types + 1] = "peripheral_hub" end
    return types
end

--- The devices a hub reaches: every attached device not on a side and no module. The registry does not say which
--- modem reached a device, so with two networks each hub lists the devices of both.
local function remoteNames()
    local names = {}
    local map = moduleMap()
    for _, id in ipairs(native.peripheral.getNames()) do
        if ccName(id) == id and not map.all[id] then names[#names + 1] = id end
    end
    return names
end

-- A monitor has CC's methods, drawn by a terminal over its TTY.
local MONITOR_METHODS = {
    "write", "scroll", "getCursorPos", "setCursorPos", "getCursorBlink", "setCursorBlink", "getSize", "clear",
    "clearLine", "getTextColour", "getTextColor", "setTextColour", "setTextColor", "getBackgroundColour",
    "getBackgroundColor", "setBackgroundColour", "setBackgroundColor", "isColour", "isColor", "blit",
    "setPaletteColour", "setPaletteColor", "getPaletteColour", "getPaletteColor", "setTextScale", "getTextScale",
}
local NATIVE_MONITOR_METHODS = { setTextScale = true, getTextScale = true }

local function monitorTerminal(id)
    local monitor = monitors[id]
    if monitor == nil then
        local handle = native.peripheral.call(id, "getTty")
        local stdout = handle.getStdout()
        local monitorTerm, restore = newTerminal(function(data) stdout.write(data) end, handle, {})
        monitor = { term = monitorTerm, restore = restore }
        monitors[id] = monitor
    end
    return monitor.term
end

local REDSTONE_METHODS = {
    "setOutput", "getOutput", "getInput", "setAnalogOutput", "setAnalogueOutput", "getAnalogOutput",
    "getAnalogueOutput", "getAnalogInput", "getAnalogueInput", "setBundledOutput", "getBundledOutput",
    "getBundledInput", "testBundledInput",
}
local HUB_METHODS = {
    "getNamesRemote", "isPresentRemote", "getTypeRemote", "hasTypeRemote", "getMethodsRemote", "callRemote",
    "getNameLocal",
}

-- CC's methods for the types it knows.
local CC_METHODS = {
    drive = { "isDiskPresent", "getDiskLabel", "setDiskLabel", "hasData", "getMountPath", "hasAudio", "getAudioTitle",
        "playAudio", "stopAudio", "ejectDisk", "getDiskID" },
    printer = { "write", "getCursorPos", "setCursorPos", "getPageSize", "newPage", "endPage", "setPageTitle",
        "getInkLevel", "getPaperLevel" },
    speaker = { "playNote", "playSound", "playAudio", "stop" },
    computer = { "turnOn", "shutdown", "reboot", "getID", "isOn", "getLabel" },
    command = { "getCommand", "setCommand", "runCommand" },
    modem = { "open", "isOpen", "close", "closeAll", "transmit", "isWireless" },
    monitor = MONITOR_METHODS,
    redstone_relay = REDSTONE_METHODS,
    workbench = { "craft" },
    inventory = { "size", "list", "getItemDetail", "getItemLimit", "pushItems", "pullItems" },
    fluid_storage = { "tanks", "pushFluid", "pullFluid" },
    energy_storage = { "getEnergy", "getEnergyCapacity" },
}
CC_METHODS.turtle = CC_METHODS.computer

local peripheral = {}

--- The methods a device has in CraftOS, as a list and a set.
local function methodsOf(id)
    local list, has, known = {}, {}, false
    local function add(methods)
        for _, method in ipairs(methods) do
            if not has[method] then has[method], list[#list + 1] = true, method end
        end
    end
    for _, kind in ipairs(nativeTypes(id)) do
        if CC_METHODS[kind] then known = true add(CC_METHODS[kind]) end
    end
    if isHub(id) then add(HUB_METHODS) end
    if not known then add(native.peripheral.getMethods(id) or {}) end
    return list, has
end

-- Methods whose shape differs from ours, by type: function(id, …). Declared first: the hub's refer to it.
local ADAPTERS
ADAPTERS = {
    printer = {
        getCursorPos = function(id)
            local position = native.peripheral.call(id, "getCursorPos")
            return position.x, position.y
        end,
        getPageSize = function(id)
            local size = native.peripheral.call(id, "getPageSize")
            return size.width, size.height
        end,
    },
    monitor = {},
    redstone_relay = {},
    -- CC's workbench: true, or false and CC's reason.
    workbench = {
        craft = function(_, limit)
            local result = table.pack(pcall(craftosTurtle.craft, limit))
            if result[1] then return true end
            local err = result[2]
            if type(err) == "table" and type(err.code) == "string" and err.code:find("^ERR_TURTLE_") then
                return false, message(err)
            end
            error(message(err), 2)
        end,
    },
    peripheral_hub = {
        getNamesRemote = function() return remoteNames() end,
        isPresentRemote = function(_, name)
            for _, id in ipairs(remoteNames()) do if id == name then return true end end
            return false
        end,
        getTypeRemote = function(hub, name)
            if not ADAPTERS.peripheral_hub.isPresentRemote(hub, name) then return nil end
            return peripheral.getType(name)
        end,
        hasTypeRemote = function(hub, name, kind)
            if not ADAPTERS.peripheral_hub.isPresentRemote(hub, name) then return nil end
            return peripheral.hasType(name, kind)
        end,
        getMethodsRemote = function(hub, name)
            if not ADAPTERS.peripheral_hub.isPresentRemote(hub, name) then return nil end
            return peripheral.getMethods(name)
        end,
        callRemote = function(hub, name, method, ...)
            if not ADAPTERS.peripheral_hub.isPresentRemote(hub, name) then error("No peripheral attached", 2) end
            return peripheral.call(name, method, ...)
        end,
    },
}
-- A modem's channels as CraftOS sees them. The JS OS keeps NET_CHANNEL open on every modem (internal/net's datagrams)
-- and programs of other languages may open channels too, so CraftOS keeps its own: isOpen answers from them, a
-- modem_message reaches CC only on one of them, and close / closeAll close a channel on the modem only where CraftOS
-- was the one that opened it (never NET_CHANNEL). A message goes out as CC sends it: number and boolean keys stay as
-- they are (a table that is neither a list nor string-keyed is marked __keyed for the conversion), functions are left
-- out.
local NET_CHANNEL, MAX_CHANNEL = 65533, 65535
local modemChannels, modemOpened = {}, {}

local function channelsOf(id)
    local channels = modemChannels[id]
    if channels == nil then
        channels = {}
        modemChannels[id], modemOpened[id] = channels, {}
    end
    return channels
end

--- A channel argument as CC reads it (truncated, then checked), with CC's errors at the API's caller.
local function channelArg(n, value)
    if type(value) ~= "number" then error("bad argument #" .. n .. " (number expected, got " .. type(value) .. ")", 3) end
    local channel = value >= 0 and math.floor(value) or math.ceil(value)
    if channel < 0 or channel > MAX_CHANNEL then error("Expected number in range 0-65535", 3) end
    return channel
end

local KEYED = { __keyed = true }

--- A copy of a message as it travels; cycles stay cycles (the conversion refuses them, as before).
local function wireValue(value, copies)
    local kind = type(value)
    if kind == "function" or kind == "thread" or kind == "userdata" then return nil end
    if kind ~= "table" then return value end
    if copies[value] then return copies[value] end
    local copy = {}
    copies[value] = copy
    local count, strings = 0, true
    for key, item in pairs(value) do
        count = count + 1
        if type(key) ~= "string" then strings = false end
        copy[key] = wireValue(item, copies)
    end
    if not strings and not (count > 0 and count == #value) then setmetatable(copy, KEYED) end
    return copy
end

local function closeOnModem(id, channel)
    if modemOpened[id][channel] then
        modemOpened[id][channel] = nil
        if channel ~= NET_CHANNEL then pcall(native.peripheral.call, id, "close", channel) end
    end
end

ADAPTERS.modem = {
    open = function(id, value)
        local channel = channelArg(1, value)
        local channels = channelsOf(id)
        if channels[channel] then return end
        if not call(2, native.peripheral.call, id, "isOpen", channel) then
            call(2, native.peripheral.call, id, "open", channel)
            modemOpened[id][channel] = true
        end
        channels[channel] = true
    end,
    isOpen = function(id, value)
        local channel = channelArg(1, value)
        return channelsOf(id)[channel] == true
    end,
    close = function(id, value)
        local channel = channelArg(1, value)
        channelsOf(id)[channel] = nil
        closeOnModem(id, channel)
    end,
    closeAll = function(id)
        local channels = channelsOf(id)
        for channel in pairs(channels) do
            channels[channel] = nil
            closeOnModem(id, channel)
        end
    end,
    transmit = function(id, channel, replyChannel, message)
        channel, replyChannel = channelArg(1, channel), channelArg(2, replyChannel)
        call(2, native.peripheral.call, id, "transmit", channel, replyChannel, wireValue(message, {}))
    end,
}

-- CraftOS's channels close with it, as with a CC computer that shuts down.
finishHooks[#finishHooks + 1] = function()
    for id in pairs(modemChannels) do ADAPTERS.modem.closeAll(id) end
end

for _, method in ipairs(MONITOR_METHODS) do
    if not NATIVE_MONITOR_METHODS[method] then
        ADAPTERS.monitor[method] = function(id, ...) return monitorTerminal(id)[method](...) end
    end
end
for _, method in ipairs(REDSTONE_METHODS) do
    ADAPTERS.redstone_relay[method] = function(id, ...)
        return redstoneMethods(function(name, ...) return native.peripheral.call(id, name, ...) end)[method](...)
    end
end

function peripheral.isPresent(name) return deviceOf(name) ~= nil end
function peripheral.getType(name)
    local id = deviceOf(name)
    if id == nil then return nil end
    return table.unpack(typesOf(id))
end
function peripheral.hasType(name, kind)
    local id = deviceOf(name)
    if id == nil then return nil end
    for _, each in ipairs(typesOf(id)) do if each == kind then return true end end
    return false
end
function peripheral.getMethods(name)
    local id = deviceOf(name)
    if id == nil then return nil end
    return (methodsOf(id))
end
function peripheral.call(name, method, ...)
    if type(name) ~= "string" then error("bad argument #1 (string expected, got " .. type(name) .. ")", 2) end
    if type(method) ~= "string" then error("bad argument #2 (string expected, got " .. type(method) .. ")", 2) end
    local id = deviceOf(name)
    if id == nil then error("No peripheral attached", 2) end
    local _, has = methodsOf(id)
    if not has[method] then error("No such method " .. method, 2) end
    for _, kind in ipairs(typesOf(id)) do
        local adapter = ADAPTERS[kind] and ADAPTERS[kind][method]
        -- A tail call, so the adapter's errors name the caller.
        if adapter then return adapter(id, ...) end
    end
    return ccResults(call(2, native.peripheral.call, id, method, ...))
end

-- The names devices had when they were attached, for their detach, when a side no longer says (false: hidden by a
-- module).
local deviceNames = {}
for _, id in ipairs(native.peripheral.getNames()) do deviceNames[id] = ccName(id) or false end

nativeEvents.peripheral = function(id)
    modules = nil
    -- Gone again before CraftOS saw it come (a module equipped and taken out at once): neither event.
    if native.peripheral.getType(id) == nil then
        deviceNames[id] = false
        return
    end
    local name = ccName(id)
    deviceNames[id] = name or false
    if name then hostQueue("peripheral", name) end
end
nativeEvents.peripheral_detach = function(id)
    modules = nil
    monitors[id] = nil
    modemChannels[id], modemOpened[id] = nil, nil
    local name = deviceNames[id]
    if name == nil then name = id end
    deviceNames[id] = nil
    if name then hostQueue("peripheral_detach", name) end
end
-- CC's device events name the device as CC does (none for a hidden one); monitor_touch has the cell only.
for _, event in ipairs({ "disk", "disk_eject", "speaker_audio_empty", "monitor_resize" }) do
    nativeEvents[event] = function(id, ...)
        local name = ccName(id)
        if name then hostQueue(event, name, ...) end
    end
end
-- A modem message reaches CC only on a channel CraftOS opened, and never as one of internal/net's datagrams.
nativeEvents.modem_message = function(id, channel, replyChannel, message, distance)
    local name = ccName(id)
    local channels = modemChannels[id]
    if not name or not channels or not channels[channel] then return end
    if channel == NET_CHANNEL and type(message) == "table" and message.dgram == 1 then return end
    hostQueue("modem_message", name, channel, replyChannel, message, distance)
end
nativeEvents.monitor_touch = function(id, x, y)
    local name = ccName(id)
    if name then hostQueue("monitor_touch", name, x, y) end
end
-- CC's term_resize is the resize of CraftOS's own terminal; other TTYs (a monitor's has monitor_resize) are not CC's.
nativeEvents.tty_resize = function(id)
    if tty and id == tty.getId() then hostQueue("term_resize") end
end

-- ── http: the native layer under CC's rom/apis/http/http.lua ─────────────────────────────────
-- CC's native request, checkURL and websocket answer true, or false and a reason, and pair their events by URL: our
-- events' request ids are dropped. Responses and websockets are CC's handles. Without internal/http (HTTP turned off
-- on the server) there is no http global, as in CC.

local nativeHttpOk, nativeHttp = pcall(require, "internal/http")
local http
if nativeHttpOk and nativeHttp ~= nil then
    http = {}

    --- The string headers of a table; CC skips others.
    local function stringHeaders(headers)
        local result = {}
        if type(headers) ~= "table" then return result end
        for name, value in pairs(headers) do
            if type(name) == "string" and type(value) == "string" then result[name] = value end
        end
        return result
    end

    --- A failure CC raises rather than answers with false.
    local function raises(text)
        return text:find("^Too many") ~= nil or text == "Websocket connections are disabled"
    end

    --- Queue a native request: true, or false and the reason.
    local function queued(level, f, options)
        local ok, err = pcall(f, options)
        if ok then return true end
        local text = message(err)
        if raises(text) then error(text, level + 1) end
        return false, text
    end

    --- CC's response handle: our read handle's methods, the status as two values, the headers as a table (repeated
    --- ones joined by commas).
    local function ccResponse(response)
        if response == nil then return nil end
        local handle = ccHandle(response)
        function handle.getResponseCode()
            local status = call(2, response.getResponseCode)
            return status.code, status.message
        end
        function handle.getResponseHeaders()
            local headers = {}
            for _, pair in ipairs(call(2, response.getResponseHeaders)) do
                local name, value = pair[1], pair[2]
                headers[name] = headers[name] and headers[name] .. "," .. value or value
            end
            return headers
        end
        return handle
    end

    --- CC's websocket handle: receive waits for this URL's websocket_message in CraftOS's event queue.
    local function ccWebsocket(url, websocket)
        local handle, closed = {}, false
        local function isClosed()
            if not closed then
                local ok, status = pcall(websocket.getCloseStatus)
                closed = ok and status ~= nil
            end
            return closed
        end
        function handle.receive(timeout)
            if timeout ~= nil and type(timeout) ~= "number" then
                error("bad argument #1 (number expected, got " .. type(timeout) .. ")", 2)
            end
            if isClosed() then error("attempt to use a closed file", 2) end
            local timer = timeout and hostStartTimer(timeout)
            while true do
                local event, first, second, third = os.pullEvent()
                if event == "websocket_message" and first == url then
                    if timer then os.cancelTimer(timer) end
                    return second, third
                elseif event == "websocket_closed" and first == url then
                    closed = true
                    if timer then os.cancelTimer(timer) end
                    return nil
                elseif event == "timer" and first == timer then
                    return nil
                end
            end
        end
        function handle.send(text, binary)
            if type(text) == "number" then text = tostring(text) end
            if type(text) ~= "string" then error("bad argument #1 (string expected, got " .. type(text) .. ")", 2) end
            if isClosed() then error("attempt to use a closed file", 2) end
            call(2, websocket.send, text, binary == true)
        end
        function handle.close()
            closed = true
            call(2, websocket.close)
        end
        return handle
    end

    function http.request(url, body, headers, binary)
        local options
        if type(url) == "table" then
            options = {
                url = url.url, body = url.body, headers = stringHeaders(url.headers), binary = url.binary == true,
                method = type(url.method) == "string" and url.method:upper() or nil, redirect = url.redirect,
                timeout = url.timeout,
            }
        else
            options = { url = url, body = body, headers = stringHeaders(headers), binary = binary == true }
        end
        if options.method == "CONNECT" then error("Unsupported HTTP method", 2) end
        return queued(2, nativeHttp.request, options)
    end

    function http.checkURL(url) return queued(2, nativeHttp.checkURL, url) end

    function http.websocket(url, headers)
        local options
        if type(url) == "table" then
            options = { url = url.url, headers = stringHeaders(url.headers), timeout = url.timeout }
        else
            options = { url = url, headers = stringHeaders(headers) }
        end
        return queued(2, nativeHttp.websocket, options)
    end

    nativeEvents.http_success = function(_, url, response) hostQueue("http_success", url, ccResponse(response)) end
    nativeEvents.http_failure = function(_, url, reason, response)
        hostQueue("http_failure", url, reason, ccResponse(response))
    end
    nativeEvents.websocket_success = function(_, url, websocket)
        hostQueue("websocket_success", url, ccWebsocket(url, websocket))
    end
    nativeEvents.websocket_failure = function(_, url, reason) hostQueue("websocket_failure", url, reason) end
    nativeEvents.websocket_message = function(_, url, text, binary) hostQueue("websocket_message", url, text, binary) end
    nativeEvents.websocket_closed = function(_, url, reason, code) hostQueue("websocket_closed", url, reason, code) end
end

-- ── commands: the native layer under CC's rom/apis/command/commands.lua ─────────────────────────
-- Only on a command computer (internal/commands). exec answers as CC's: success, the command's messages as lines and
-- the affected count; a failed command or disabled command blocks are false and the messages, not errors. execAsync
-- runs the command without blocking CraftOS and queues CC's task_complete. Ours (getDimension, getEntities) are not
-- CC's.

-- Our task_complete events (of loop.call's work; CraftOS's natives otherwise block) carry our ids, not CC's: only
-- execAsync's own, with CraftOS's ids, reach CC code.
nativeEvents.task_complete = function() end

local nativeCommandsOk, nativeCommands = pcall(require, "internal/commands")
local commands
if nativeCommandsOk and nativeCommands ~= nil then
    commands = {}

    local function lines(text, into)
        for line in tostring(text or ""):gmatch("([^\n]*)\n") do into[#into + 1] = line end
        return into
    end

    --- Whether a native failure is a command's own outcome rather than an error.
    local function expected(err)
        return type(err) == "table" and (err.code == "ERR_COMMAND_FAILED" or err.code == "ERR_COMMANDS_DISABLED")
    end

    --- CC's results of a command from the native's output or expected failure.
    local function ccExec(err, output)
        if err == nil then return true, lines(output.stderr, lines(output.stdout, {})), output.affected end
        if err.code == "ERR_COMMANDS_DISABLED" then return false, { "Command blocks disabled by server" } end
        return false, lines(err.stderr, lines(err.stdout, {})), 0
    end

    function commands.exec(command)
        local ok, result = pcall(nativeCommands.exec, command)
        if ok then return ccExec(nil, result) end
        if expected(result) then return ccExec(result) end
        error(message(result), 2)
    end

    local lastTask = 0
    function commands.execAsync(command)
        if type(command) ~= "string" then error("bad argument #1 (string expected, got " .. type(command) .. ")", 2) end
        lastTask = lastTask + 1
        local id = lastTask
        loop.call(function(err, output)
            if err == nil or expected(err) then
                hostQueue("task_complete", id, true, ccExec(err, output))
            else
                hostQueue("task_complete", id, false, message(err))
            end
        end, nativeCommands.exec, command)
        return id
    end

    function commands.list(...) return call(2, nativeCommands.list, ...) end
    function commands.getBlockPosition()
        local position = call(2, nativeCommands.getBlockPosition)
        return position.x, position.y, position.z
    end
    commands.getBlockInfo = ccFunction(nativeCommands.getBlockInfo)
    commands.getBlockInfos = ccFunction(nativeCommands.getBlockInfos)
end

-- ── turtle: the native layer under CC's rom/apis/turtle/turtle.lua ─────────────────────────────
-- Only on a turtle (internal/turtle). CC's old functions over ours (#97 P2b, Q6): dig, attack and place act with the
-- hands (place is a use), an action answers true or false and CC's reason (our failures with an ERR_TURTLE_ code
-- carry CC's message), slots count from 1, fuel is energy per move, equipLeft / equipRight are the hands. None of
-- ours: modules, the burner, energy rates, facing, entities.
--
-- CC's 16 slots are a 4 x 4 laid by row and column onto the turtle's own square (#97 P3, Q11): 3 x 3 on a normal
-- turtle, 4 x 4 on an advanced one. The slots a normal turtle lacks (4, 8, 12 and 13 to 16) are empty, have no room
-- and can be selected: an empty selection of CraftOS's own, which the item actions treat as an empty slot. A larger
-- turtle's further rows and columns stay out of CC's sight. CC's crafting layout (1-3, 5-7, 9-11) lands on the 3 x 3.

local nativeTurtleOk, nativeTurtle = pcall(require, "internal/turtle")
local turtle
if nativeTurtleOk and nativeTurtle ~= nil then
    turtle = {}

    --- A turtle action as CC's: true, or false and the reason. Our failures (ERR_TURTLE_…) are CC's false and
    --- message; other errors (arguments) are raised at the caller (the functions below tail-call it).
    local function action(f, ...)
        local result = table.pack(pcall(f, ...))
        if not result[1] then
            local err = result[2]
            if type(err) == "table" and type(err.code) == "string" and err.code:find("^ERR_TURTLE_") then
                return false, message(err)
            end
            error(message(err), 2)
        end
        local value, reason = result[2], result[3]
        if value == false or value == 0 or value == nil or reason ~= nil then return false, reason end
        return true
    end

    local CC_SLOTS, CC_WIDTH = 16, 4
    local nativeSize = nativeTurtle.getInventorySize()
    local nativeWidth = math.floor(math.sqrt(nativeSize) + 0.5)
    -- The selected CC slot while it is one the turtle lacks; nil while the turtle's own selection counts.
    local missingSelected

    --- CC's slot as the turtle's, or nil for one it lacks.
    local function toNative(slot)
        local row, column = math.floor((slot - 1) / CC_WIDTH), (slot - 1) % CC_WIDTH
        if row >= nativeWidth or column >= nativeWidth then return nil end
        return row * nativeWidth + column + 1
    end

    --- The turtle's slot as CC's, or nil for one out of CC's sight.
    local function toCC(slot)
        local row, column = math.floor((slot - 1) / nativeWidth), (slot - 1) % nativeWidth
        if row >= CC_WIDTH or column >= CC_WIDTH then return nil end
        return row * CC_WIDTH + column + 1
    end

    --- A slot argument checked as CC does (1 to 16), raised at `level` (by default the caller of the function calling
    --- this).
    local function ccSlot(index, slot, level)
        level = level or 3
        if type(slot) ~= "number" then
            error("bad argument #" .. index .. " (number expected, got " .. type(slot) .. ")", level)
        end
        slot = math.floor(slot)
        if slot < 1 or slot > CC_SLOTS then error("Slot number " .. slot .. " out of range", level) end
        return slot
    end

    --- The turtle's slot an optional CC slot argument names (the selected one if nil); nil for one it lacks.
    local function nativeSlot(index, slot)
        if slot == nil then
            if missingSelected then return nil end
            return call(3, nativeTurtle.getSelectedSlot)
        end
        return toNative(ccSlot(index, slot, 4))
    end

    for _, name in ipairs({
        "forward", "back", "up", "down", "turnLeft", "turnRight", "dig", "digUp", "digDown", "attack", "attackUp",
        "attackDown", "drop", "dropUp", "dropDown", "suck", "suckUp", "suckDown",
    }) do
        local f = nativeTurtle[name]
        -- dig / attack take CC's side ("left" / "right"), which names our hand.
        turtle[name] = function(...) return action(f, ...) end
    end
    for _, name in ipairs({ "drop", "dropUp", "dropDown" }) do
        local f = turtle[name]
        turtle[name] = function(...)
            if missingSelected then return false, "No items to drop" end
            return f(...)
        end
    end
    --- Whether CC's place uses the block in front rather than the item on it: only CC's turtle_can_use blocks.
    local function canUse(inspect)
        local ok, info = pcall(inspect)
        if not ok or type(info) ~= "table" then return false end
        local tags = info.tags or {}
        return info.name == "minecraft:composter" or tags["minecraft:beehives"] == true
            or tags["minecraft:cauldrons"] == true
    end

    -- CC's place puts down the selected item: as the ROM's placeFrom, it goes into the hand without a mining tool for
    -- the use, and the hand's own item comes back afterwards (what the use leaves stays in the slot). It sneaks, as
    -- CC uses no block but its turtle_can_use ones (a chest behind the space in front is not opened).
    for name, native in pairs({ place = "use", placeUp = "useUp", placeDown = "useDown" }) do
        local f = nativeTurtle[native]
        local inspect = nativeTurtle[native:gsub("^use", "inspect")]
        turtle[name] = function(text)
            if text ~= nil and type(text) ~= "string" then
                error("bad argument #1 (string expected, got " .. type(text) .. ")", 2)
            end
            if missingSelected then return false, "No items to place" end
            local slot = call(2, nativeTurtle.getSelectedSlot)
            if call(2, nativeTurtle.getItemCount, slot) == 0 then return false, "No items to place" end
            local hand = call(2, nativeTurtle.isMiningTool, "right") and "left" or "right"
            local held, why = action(nativeTurtle.equip, hand, slot)
            if not held then return false, why end
            local result = table.pack(pcall(action, f, hand, { sneak = not canUse(inspect), text = text }))
            action(nativeTurtle.equip, hand, slot)
            if not result[1] then error(result[2], 0) end
            return result[2], result[3]
        end
    end
    function turtle.transferTo(slot, count)
        local target = toNative(ccSlot(1, slot))
        if missingSelected then return false end
        if target == nil then
            if call(2, nativeTurtle.getItemCount) == 0 then return false end
            return false, "No space for items"
        end
        if count == nil then return action(nativeTurtle.transferTo, target) end
        return action(nativeTurtle.transferTo, target, count)
    end
    for name, native in pairs({ inspect = "inspect", inspectUp = "inspectUp", inspectDown = "inspectDown" }) do
        local f = nativeTurtle[native]
        turtle[name] = function()
            local info, reason = call(2, f)
            if info == nil or reason ~= nil then return false, reason or "No block to inspect" end
            return true, info
        end
    end
    function turtle.select(slot)
        slot = ccSlot(1, slot)
        local target = toNative(slot)
        if target == nil then
            missingSelected = slot
        else
            call(2, nativeTurtle.select, target)
            missingSelected = nil
        end
        return true
    end
    function turtle.getSelectedSlot()
        return missingSelected or toCC(call(2, nativeTurtle.getSelectedSlot)) or 1
    end
    function turtle.getItemCount(slot)
        local target = nativeSlot(1, slot)
        if target == nil then return 0 end
        return call(2, nativeTurtle.getItemCount, target)
    end
    function turtle.getItemSpace(slot)
        local target = nativeSlot(1, slot)
        if target == nil then return 0 end
        return call(2, nativeTurtle.getItemSpace, target)
    end
    function turtle.getItemDetail(slot, detailed)
        local target = nativeSlot(1, slot)
        if target == nil then return nil end
        return ccResults(call(2, nativeTurtle.getItemDetail, target, detailed))
    end
    function turtle.compareTo(slot)
        local target = toNative(ccSlot(1, slot))
        local selected = not missingSelected and call(2, nativeTurtle.getSelectedSlot) or nil
        if selected and target then return call(2, nativeTurtle.compareTo, target) end
        -- A slot the turtle lacks is empty: it matches only an empty slot.
        local other = selected or target
        return other == nil or call(2, nativeTurtle.getItemCount, other) == 0
    end
    for _, name in ipairs({ "detect", "detectUp", "detectDown" }) do
        turtle[name] = ccFunction(nativeTurtle[name])
    end
    -- An empty selection matches no block, only air or a fluid.
    for name, detect in pairs({ compare = "detect", compareUp = "detectUp", compareDown = "detectDown" }) do
        local f = ccFunction(nativeTurtle[name])
        turtle[name] = function()
            if missingSelected then return not call(2, nativeTurtle[detect]) end
            return f()
        end
    end

    --- CC's fuel is moves: our energy over the energy a move costs; "unlimited" when moving costs nothing.
    local function perMove()
        if not call(3, nativeTurtle.isEnergyNeeded) then return nil end
        local cost = call(3, nativeTurtle.getEnergyPerMovement)
        if cost <= 0 then return nil end
        return cost
    end
    function turtle.getFuelLevel()
        local cost = perMove()
        if cost == nil then return "unlimited" end
        return math.floor(call(2, nativeTurtle.getEnergy) / cost)
    end
    function turtle.getFuelLimit()
        local cost = perMove()
        if cost == nil then return "unlimited" end
        return math.floor(call(2, nativeTurtle.getEnergyCapacity) / cost)
    end

    -- CC's refuel turns fuel into fuel level at once; ours burns in the burner over time (no invented rights): an item
    -- goes from the selected slot into the burner, is lit, and refuel waits until its energy is in or the turtle is
    -- full, item after item up to count. An energy item (a battery) discharges in the burner instead. What the burner
    -- keeps (an empty bucket, the battery) comes back into the selected slot once it is empty, else into a free one.
    local function burning()
        local burner = call(4, nativeTurtle.getBurner)
        return burner.burning or burner.feeding
    end
    local function full() return call(4, nativeTurtle.getEnergy) >= call(4, nativeTurtle.getEnergyCapacity) end
    local function wait() call(4, native.system.sleep, 1) end
    local function storedEnergy(slot)
        local item = call(4, nativeTurtle.getItemDetail, slot)
        return item and item.energy and item.energy.stored
    end
    local function isFuel()
        local ok, err = pcall(nativeTurtle.fillBurner, 0)
        if ok then return true end
        if type(err) == "table" and err.code == "ERR_TURTLE_NOT_FUEL" then return false end
        error(message(err), 4)
    end
    --- Empty the burner's leftovers into the selected slot if it is empty, else into a free slot; false if none.
    local function clearBurner(slot)
        if call(4, nativeTurtle.getBurner).item == nil then return true end
        local target = call(4, nativeTurtle.getItemCount, slot) == 0 and slot or nil
        for i = 1, nativeSize do
            if target then break end
            if call(4, nativeTurtle.getItemCount, i) == 0 then target = i end
        end
        if not target then return false end
        call(4, nativeTurtle.select, target)
        call(4, nativeTurtle.emptyBurner)
        call(4, nativeTurtle.select, slot)
        return true
    end

    function turtle.refuel(count)
        if count ~= nil and type(count) ~= "number" then
            error("bad argument #1 (number expected, got " .. type(count) .. ")", 2)
        end
        count = count or math.huge
        if count < 0 then error("Refuel count " .. count .. " out of range", 2) end
        if missingSelected then return false, "No items to combust" end
        local slot = call(2, nativeTurtle.getSelectedSlot)
        if call(2, nativeTurtle.getItemCount, slot) == 0 then return false, "No items to combust" end
        local battery = (storedEnergy(slot) or 0) > 0
        if not battery and (storedEnergy(slot) ~= nil or not isFuel()) then return false, "Items not combustible" end
        if count == 0 then return true end

        while burning() and not full() do wait() end
        local used = 0
        while used < count and not full() and call(2, nativeTurtle.getItemCount, slot) > 0 do
            if burning() or not clearBurner(slot) then break end
            -- What an item leaves in the slot (a lava bucket's empty bucket, a drained battery) is no fuel.
            if battery and (storedEnergy(slot) or 0) <= 0 or not battery and not isFuel() then break end
            call(2, nativeTurtle.fillBurner, 1)
            used = used + 1
            if battery then
                call(2, nativeTurtle.setBurnerMode, "discharge")
                repeat
                    wait()
                    local item = call(2, nativeTurtle.getBurner).item
                    local left = item and item.energy and item.energy.stored or 0
                until left <= 0 or full()
                call(2, nativeTurtle.setBurnerMode, "off")
            else
                call(2, nativeTurtle.burn)
                repeat wait() until not burning() or full()
            end
            clearBurner(slot)
        end
        return true
    end

    -- CC's equipLeft / equipRight swap the selected slot with that side's upgrade; here with that hand (20.3, Q3):
    -- CC's names for ours, nothing new. A turtle without hands has none to swap with.
    for side, suffix in pairs({ left = "Left", right = "Right" }) do
        turtle["equip" .. suffix] = function()
            if not call(2, nativeTurtle.hasHands) then return false, "No hands" end
            -- An empty selection the turtle lacks takes nothing out of the hand.
            if missingSelected then
                if call(2, nativeTurtle.getHand, side) == nil then return true end
                return false, "No space for items"
            end
            local ok, err = pcall(nativeTurtle.equip, side)
            if ok then return true end
            if type(err) == "table" and type(err.code) == "string" and err.code:find("^ERR_TURTLE_") then
                return false, message(err)
            end
            error(message(err), 2)
        end
        turtle["getEquipped" .. suffix] = function() return ccResults(call(2, nativeTurtle.getHand, side)) end
    end

    -- Our turtle events CC has no counterpart of.
    for _, event in ipairs({ "turtle_burner", "turtle_burnt", "turtle_tool_broken" }) do
        nativeEvents[event] = function() end
    end
end

-- ── pocket: CC's pocket API ──────────────────────────────────────────────────────────────────
-- Only on a pocket computer (internal/pocket). CC's upgrade on "back" is module slot 1 here (20.3, Q4): equipBack
-- puts a module from the player's inventory there (one already there comes out), unequipBack takes it out; they
-- answer as CC's. None of ours (modules by slot, actions, facing, energy, the player module); pocket_action and the
-- player events are not CC's.

local nativePocketOk, nativePocket = pcall(require, "internal/pocket")
local pocket
if nativePocketOk and nativePocket ~= nil and nativeCarrier == nativePocket then
    pocket = {}
    local REASONS = {
        ERR_POCKET_NO_PLAYER = "Cannot find player",
        ERR_POCKET_NOT_MODULE = "Cannot find a valid upgrade",
        ERR_POCKET_NO_SPACE = "Cannot find a valid upgrade",
    }
    local function back(f, ...)
        local result = table.pack(pcall(f, ...))
        -- The module on "back" changed now; its peripheral event comes later.
        modules = nil
        if not result[1] then
            local err = result[2]
            local reason = type(err) == "table" and REASONS[err.code]
            if reason then return false, reason end
            error(message(err), 3)
        end
        if result[2] == false or result[3] ~= nil then return false, result[3] end
        return true
    end
    function pocket.equipBack() return back(nativePocket.equipModule, 1) end
    function pocket.unequipBack() return back(nativePocket.unequipModule, 1) end

    for _, event in ipairs({
        "pocket_action", "player_use", "player_attack", "player_inventory", "player_damage", "player_burning",
        "player_effect",
    }) do
        nativeEvents[event] = function() end
    end
end

-- ── The globals CC's bios expects, then the bios ──────────────────────────────────

local globals = _G
-- The process's streams, which io.write and print write to, are made before their globals go.
local _ = process.stdout, process.stderr
-- A palette CraftOS changed goes back also when the process ends some other way (an error, a signal).
process.on("exit", function() restorePalette() end)
globals.fs, globals.term, globals.redstone, globals.rs, globals.peripheral = fs, term, redstone, redstone, peripheral
globals.http, globals.commands, globals.turtle, globals.pocket = http, commands, turtle, pocket
globals._HOST = system.getHost()
-- Our runtime's helpers that CC has no counterpart of.
os.exit, os.getenv = nil, nil
globals.process, globals.console = nil, nil
-- CC programs get their require from the shell (cc.require), whose package.loaded starts as a copy of the registry's
-- _LOADED: the native modules put there are found by name (`require("internal/fs")`), without a change to CC's files.
local registry = debug.getregistry()
registry._LOADED = registry._LOADED or {}
for _, name in ipairs(require("internal/process").natives()) do
    local ok, module = pcall(require, name)
    if ok and module ~= nil then registry._LOADED[name] = module end
end
globals.require, globals.io = nil, nil


--- What the bios reads and then removes: the script to run, and how its outcome reaches the exit code.
globals._CRAFTOS = {
    script = script,
    finished = function(ok) exitCode = ok and 0 or 1 end,
}

-- The bios is not under rom/ (CraftOS's fs would look in its ROM): it is read from the computer directly.
local source = native.fs.readFile("/rom/craftos/bios.lua")
local bios, err = load(source, "@bios.lua", "t", globals)
if not bios then
    write("craftos: " .. tostring(err) .. "\n")
    exit(1)
end

-- ── Input: the terminal's keys and mouse as CC's key, key_up, char, paste and mouse events ──────────────────

-- Once raw, CraftOS asks the terminal for the kitty keyboard protocol (presses, repeats and releases of every key,
-- the modifier keys too, with the text a key types): CC programs see Ctrl or Alt alone (edit's menu). Pasted text
-- comes bracketed. Plain bytes (a pipe, typed text without a key) are decoded as a terminal sends them.
local KITTY_FLAGS = 27 -- disambiguate (1), event types (2), all keys (8), their text (16)

-- GLFW key codes, as CC's keys API has them.
local KEY = { space = 32, escape = 256, enter = 257, tab = 258, backspace = 259, insert = 260, delete = 261,
    right = 262, left = 263, down = 264, up = 265, pageUp = 266, pageDown = 267, home = 268, ["end"] = 269,
    f1 = 290, leftCtrl = 341, rightCtrl = 345, c = 67, t = 84 }
local CONTROL = { ["\r"] = KEY.enter, ["\n"] = KEY.enter, ["\t"] = KEY.tab, ["\127"] = KEY.backspace, ["\8"] = KEY.backspace }
-- The final character (and number) of CSI / SS3 sequences: cursor, editing and function keys.
local FINAL = { A = KEY.up, B = KEY.down, C = KEY.right, D = KEY.left, H = KEY.home, F = KEY["end"],
    P = KEY.f1, Q = KEY.f1 + 1, R = KEY.f1 + 2, S = KEY.f1 + 3 }
local TILDE = { [1] = KEY.home, [2] = KEY.insert, [3] = KEY.delete, [4] = KEY["end"], [5] = KEY.pageUp,
    [6] = KEY.pageDown, [7] = KEY.home, [8] = KEY["end"], [11] = KEY.f1, [12] = KEY.f1 + 1, [13] = KEY.f1 + 2,
    [14] = KEY.f1 + 3, [15] = KEY.f1 + 4, [17] = KEY.f1 + 5, [18] = KEY.f1 + 6, [19] = KEY.f1 + 7, [20] = KEY.f1 + 8,
    [21] = KEY.f1 + 9, [23] = KEY.f1 + 10, [24] = KEY.f1 + 11 }
-- The kitty protocol's numbers for keys without a character (InputEncoder.kittyCode).
local KITTY = { [27] = KEY.escape, [13] = KEY.enter, [9] = KEY.tab, [127] = KEY.backspace, [57358] = 280,
    [57359] = 281, [57360] = 282, [57361] = 283, [57362] = 284, [57363] = 348, [57441] = 340, [57442] = 341,
    [57443] = 342, [57444] = 343, [57447] = 344, [57448] = 345, [57449] = 346, [57450] = 347 }
local PRESS, REPEAT, RELEASE = 1, 2, 3
local MOD_CTRL = 4

--- The GLFW key of a kitty key number.
local function kittyKey(code)
    if code >= 97 and code <= 122 then return code - 32 end -- a–z are A–Z
    if code >= 32 and code <= 96 then return code end -- the other text keys are their ASCII code
    if code >= 57399 and code <= 57416 then return 320 + code - 57399 end -- the keypad
    if code >= 57376 and code <= 57388 then return 302 + code - 57376 end -- F13–F25
    return KITTY[code]
end

-- Ctrl+T held for a second terminates, as on a CC computer (Ctrl+R / Ctrl+S held reboot or shut down the computer
-- itself, in the client).
local terminateTimer

--- A key event with its modifiers and kind (PRESS, REPEAT, RELEASE), and the text it typed, as CC's events.
local function keyEvent(into, key, mods, kind, text)
    if key == nil then return end
    local ctrl = bit32.band(mods - 1, MOD_CTRL) ~= 0
    if ctrl and key == KEY.c and kind == PRESS then
        into[#into + 1] = { "terminate" }
        return
    end
    if kind == RELEASE then
        if terminateTimer and (key == KEY.t or key == KEY.leftCtrl or key == KEY.rightCtrl) then
            hostCancelTimer(terminateTimer)
            terminateTimer = nil
        end
        into[#into + 1] = { "key_up", key }
        return
    end
    if ctrl and key == KEY.t and kind == PRESS and terminateTimer == nil then terminateTimer = hostStartTimer(1) end
    into[#into + 1] = { "key", key, kind == REPEAT }
    if text and text ~= "" then into[#into + 1] = { "char", text } end
end

--- `CSI params final`: a kitty key report or a cursor / function key.
local function csiKey(into, params, final)
    local fields = {}
    for field in (params .. ";"):gmatch("([^;]*);") do fields[#fields + 1] = field end
    local modifiers = fields[2] or ""
    local mods, kind = modifiers:match("^(%d*):?(%d*)$")
    mods, kind = tonumber(mods) or 1, tonumber(kind) or PRESS
    if final == "u" then
        local code = tonumber((fields[1] or ""):match("^%d+"))
        if code == nil then return end
        local text
        if fields[3] then
            local chars = {}
            for point in fields[3]:gmatch("%d+") do chars[#chars + 1] = utf8.char(tonumber(point)) end
            text = table.concat(chars)
        end
        keyEvent(into, kittyKey(code), mods, kind, text)
    elseif final == "~" then
        keyEvent(into, TILDE[tonumber(fields[1])], mods, kind)
    else
        keyEvent(into, FINAL[final], mods, kind)
    end
end

-- SGR mouse reports (CSI < code ; x ; y M, m on release): the code's low bits are the button (0 left, 1 middle,
-- 2 right), 32 a drag, 64 / 65 the wheel; 4, 8 and 16 are modifiers, which CC's events do not have.
local MOUSE_BUTTON = { [0] = 1, [1] = 3, [2] = 2 }
local MOUSE_MODIFIERS = 4 + 8 + 16

--- A mouse report as CC's mouse_click, mouse_drag, mouse_up or mouse_scroll.
local function mouseEvent(into, code, x, y, final)
    code = bit32.band(code, bit32.bnot(MOUSE_MODIFIERS))
    if code >= 64 then
        into[#into + 1] = { "mouse_scroll", code == 64 and -1 or 1, x, y }
        return
    end
    local button = MOUSE_BUTTON[bit32.band(code, 3)]
    if button == nil then return end
    local name = final == "m" and "mouse_up" or bit32.band(code, 32) ~= 0 and "mouse_drag" or "mouse_click"
    into[#into + 1] = { name, button, x, y }
end

--- The events of one piece of input, in `into`.
local function decode(data, into)
    local i = 1
    while i <= #data do
        local c = data:sub(i, i)
        local byte = c:byte()
        local _, mouseEnd, code, x, y, mouseFinal = data:find("^\27%[<(%d+);(%d+);(%d+)([Mm])", i)
        if mouseEnd then
            mouseEvent(into, tonumber(code), tonumber(x), tonumber(y), mouseFinal)
            i = mouseEnd + 1
        elseif c == "\27" then
            local params, final = data:match("^%[([%d;:]*)([~A-Za-z])", i + 1)
            local ss3 = data:match("^O([A-Za-z])", i + 1)
            if params == "200" and final == "~" then
                -- Bracketed paste: CC pastes the first line only.
                local close = data:find("\27[201~", i, true)
                local text = data:sub(i + 6, (close or #data + 1) - 1)
                into[#into + 1] = { "paste", text:match("^[^\r\n]*") }
                i = close and close + 6 or #data + 1
            elseif params then
                csiKey(into, params, final)
                i = i + 2 + #params + 1
            elseif ss3 then
                keyEvent(into, FINAL[ss3], 1, PRESS)
                i = i + 3
            else
                keyEvent(into, KEY.escape, 1, PRESS)
                i = i + 1
            end
        elseif CONTROL[c] then
            keyEvent(into, CONTROL[c], 1, PRESS)
            i = i + 1
        elseif byte == 3 or byte == 20 then
            -- Ctrl+C, and CC's own Ctrl+T, without the keyboard protocol.
            into[#into + 1] = { "terminate" }
            i = i + 1
        elseif byte < 32 then
            i = i + 1
        else
            -- One character, all of its UTF-8 bytes; a letter, digit or space also as its key.
            local length = byte >= 0xF0 and 4 or byte >= 0xE0 and 3 or byte >= 0xC0 and 2 or 1
            local char = data:sub(i, i + length - 1)
            local upper = char:upper()
            if #char == 1 and upper:match("[%w ]") then into[#into + 1] = { "key", upper:byte(), false } end
            into[#into + 1] = { "char", char }
            i = i + length
        end
    end
end

-- The mouse, as on a CC computer only on an advanced (colour) one: presses, drags while a button is held (1002) and
-- releases, in SGR's form (1006).
local MOUSE_ON, MOUSE_OFF = ESC .. "[?1002h" .. ESC .. "[?1006h", ESC .. "[?1002l" .. ESC .. "[?1006l"

--- Raw mode, the keyboard protocol, bracketed paste and the mouse, on or off; finish() turns them off.
local function setRaw(on)
    if on == raw then return end
    pcall(tty.setRaw, on)
    raw = on
    if plain then return end
    local mouse = tty.isColor() and (on and MOUSE_ON or MOUSE_OFF) or ""
    write((on and ESC .. "[>" .. KITTY_FLAGS .. "u" .. ESC .. "[?2004h" or ESC .. "[<u" .. ESC .. "[?2004l") .. mouse)
end
restoreTerminal = function() setRaw(false) end

local pending, first = {}, 1
local function nextEvent(filter)
    -- Keys reach CraftOS once it waits for an event. Until then the terminal stays cooked, so Ctrl+C still interrupts a
    -- busy script (SIGINT), which raw mode would only hand over as a key.
    if not raw and tty and streams.stdin.tty then setRaw(true) end
    while first > #pending do
        pending, first = {}, 1
        local event = table.pack(hostPull())
        if event[1] == "pipe_data" and stdin and event[2] == stdin.getId() then
            if event[3] ~= nil then decode(event[3], pending) end
            stdin.acknowledge()
        elseif event[1] == "timer" and event[2] == terminateTimer then
            terminateTimer = nil
            pending[1] = { "terminate" }
        else
            pending[1] = event
        end
    end
    first = first + 1
    return pending[first - 1]
end

if stdin then stdin.setFlowing(true) end

-- The bios runs as a coroutine that gets the events it waits for, as on a CC computer.
local main = coroutine.create(bios)
local resume = {}
--- Run the bios until it ends: the process's exit code.
local function run()
    while true do
        local result = table.pack(coroutine.resume(main, table.unpack(resume, 1, resume.n or #resume)))
        if not result[1] then
            write(ESC .. "[0m\ncraftos: " .. tostring(result[2]) .. "\n")
            return 1
        end
        if coroutine.status(main) == "dead" then return exitCode end
        local filter = result[2]
        repeat resume = nextEvent(filter) until filter == nil or resume[1] == filter or resume[1] == "terminate"
    end
end

-- A failure of the machine layer itself still gives the terminal back.
local ok, code = pcall(run)
if not ok then
    write(ESC .. "[0m\ncraftos: " .. tostring(code) .. "\n")
    code = 1
end
finish(code)
