-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `readline`: line input with editing, history and Tab completion on a terminal stream (readline.ts in Lua). The line
--- editor is Java's (`internal/lineeditor`, shared with JS); this module keeps the streams, events, the history list
--- and the completer.
---
--- ```lua
--- local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
--- local name = rl:question("Name? ")              -- blocks the process
--- rl:question("Name? ", function(name) … end)     -- answered by the next line
--- rl:on("line", function(line) … end) rl:prompt() -- the program keeps running until rl:close()
--- ```
---
--- `readline/async` has the same Interface with a question() that waits in the task. Positions count from 1 (Q25):
--- `cursorTo(stream, 1)` is the first column, `rl.cursor` the first character is 1.

local events = require("events")
local errors = require("internal/errors")
local keys = require("internal/keys")
local CSI = require("internal/csi")
local inspect = require("internal/inspect")
local stream = require("internal/stream")
local lineEditor = require("internal/lineeditor")
local timers = require("internal/timer")

local EventEmitter = events.EventEmitter
local M = {}

local HISTORY_SIZE = 30
local DEFAULT_PROMPT = "> "
local DEFAULT_TAB_SIZE = 8
local MIN_CRLF_DELAY = 100

-- ── Cursor helpers ──────────────────────────────────────────────────────────────

local function callbackLater(callback)
    if type(callback) == "function" then timers.immediate(callback) end
end

local function isNaN(value)
    return type(value) == "number" and value ~= value
end

--- Move the cursor of `stream` to column `x` (from 1), and row `y` (from 1) if given.
function M.cursorTo(output, x, y, callback)
    if type(y) == "function" then callback, y = y, nil end
    if isNaN(x) then errors.raise(errors.invalidArgValue("x", x, nil, 2)) end
    if isNaN(y) then errors.raise(errors.invalidArgValue("y", y, nil, 2)) end
    if output == nil or (type(x) ~= "number" and type(y) ~= "number") then
        callbackLater(callback)
        return true
    end
    return output:write(CSI.cursorTo(x, y), callback)
end

--- Move the cursor of `stream` by `dx` columns and `dy` rows.
function M.moveCursor(output, dx, dy, callback)
    if output == nil or ((dx or 0) == 0 and (dy or 0) == 0) then
        callbackLater(callback)
        return true
    end
    return output:write(CSI.moveCursor(dx or 0, dy or 0), callback)
end

--- Clear the line of `stream`: left of the cursor (dir < 0), right of it (dir > 0) or all of it (0).
function M.clearLine(output, dir, callback)
    if output == nil then
        callbackLater(callback)
        return true
    end
    return output:write(CSI.clearLine(dir), callback)
end

--- Clear `stream` from the cursor down.
function M.clearScreenDown(output, callback)
    if output == nil then
        callbackLater(callback)
        return true
    end
    return output:write(CSI.clearScreenDown, callback)
end

-- ── Input ───────────────────────────────────────────────────────────────────────

--- Call `onInput` for each key press and each paste in the input of `input`: a TTY stream (process.stdin) delivers
--- them as "keydown" / "paste" events; any other stream is decoded from its "data", where a key's sequence may arrive
--- in pieces. Releases and modifier keys alone are skipped. Returns the events and listeners to add.
local function inputListeners(input, onInput)
    local function press(key)
        if not keys.isModifierKey(key.code) then onInput(key) end
    end
    if getmetatable(input) == stream.TtyReadStream then
        return { { "keydown", press }, { "paste", onInput } }
    end
    local decoder = keys.InputDecoder.new()
    local timer = nil
    local function deliver(inputs)
        for _, item in ipairs(inputs) do
            if item.type == keys.InputType.KEY_DOWN then press(item)
            elseif item.type == keys.InputType.PASTE then onInput(item) end
        end
    end
    return { { "data", function(data)
        if timer ~= nil then timer:cancel() end
        timer = nil
        deliver(decoder:feed(data))
        if decoder:timesOut() then
            timer = timers.after(keys.SEQUENCE_TIMEOUT_MS, function()
                timer = nil
                deliver(decoder:flush())
            end)
            timer:unref()
        end
    end } }
end

-- ── Interface ───────────────────────────────────────────────────────────────────

local Interface = setmetatable({}, { __index = EventEmitter })
M.Interface = Interface

-- What reading and setting these fields does: they live in the editor.
local getters = {
    line = function(self) return self._editor:getLine() end,
    cursor = function(self) return self._editor:getCursor() end,
    historyIndex = function(self) return self._editor:getHistoryIndex() end,
    columns = function(self) return self:_columns() or math.huge end,
}
local setters = {
    line = function(self, value) self._editor:setLine(value) end,
    cursor = function(self, value) self._editor:setCursor(value) end,
    historyIndex = function(self, value) self._editor:setHistoryIndex(value) end,
}

--- The metatable of an Interface class (subclasses get their own, `Interface.extend`).
local function classMeta(class)
    return {
        __index = function(self, key)
            local getter = getters[key]
            if getter ~= nil then return getter(self) end
            return class[key]
        end,
        __newindex = function(self, key, value)
            local setter = setters[key]
            if setter ~= nil then setter(self, value) else rawset(self, key, value) end
        end,
    }
end
Interface._meta = classMeta(Interface)

--- A subclass of Interface (readline/async's).
function Interface.extend()
    local class = setmetatable({}, { __index = Interface })
    class._meta = classMeta(class)
    return class
end

local function useAfterClose(level)
    return errors.new("Error", "ERR_USE_AFTER_CLOSE", "readline was closed", (level or 1) + 1)
end

function Interface:_write(text)
    if text ~= "" and self.output ~= nil then self.output:write(text) end
end

--- The output's width, or nil for none.
function Interface:_columns()
    local columns = self.output ~= nil and self.output.columns or nil
    if type(columns) == "number" and columns > 0 then return columns end
    return nil
end

function Interface:_syncColumns()
    self._editor:setColumns(self:_columns() or 0)
end

function Interface:_onLine(line)
    local callback = self._questionCallback
    if callback ~= nil then
        self._questionCallback = nil
        self._questionCancel = nil
        self:setPrompt(self._oldPrompt)
        callback(line)
    else
        self:emit("line", line)
    end
end

--- An entered line: into the history (whose listeners may change it), then a new line, then handed on.
function Interface:_accept(line)
    local entries = self._editor:remember(self.history, self.historySize, self.removeHistoryDuplicates)
    if entries ~= nil then
        local history = self.history
        for i = #history, 1, -1 do history[i] = nil end
        for i, entry in ipairs(entries) do history[i] = entry end
        self:emit("history", history)
    end
    self:clearLine()
    self:_onLine(line)
end

function Interface:_completes()
    return type(self.completer) == "function" and self.isCompletionEnabled
end

function Interface:_complete(text, repeated)
    local ok, completions, completeOn = pcall(self.completer, text)
    if not ok then
        self:_write("\r\nTab completion error: " .. inspect.inspect(completions) .. "\r\n")
        self:_write(self._editor:refresh())
        return
    end
    if type(completions) ~= "table" or #completions == 0 then return end
    self:_write(self._editor:complete(completions, completeOn or "", repeated))
end

--- Do what the editor asks for after a key: write its output, then accept, complete, browse the history …
function Interface:_handle(step)
    while true do
        self:_write(step.output)
        local action = step.action
        if action == "accept" then
            self:_accept(step.line)
            if step.rest == nil then return end
            -- The rest of typed text after its line ending.
            step = self._editor:type(step.rest)
        elseif action == "interrupt" then
            if self:listenerCount("SIGINT") > 0 then self:emit("SIGINT") else self:close() end
            return
        elseif action == "close" then
            self:close()
            return
        elseif action == "previous" or action == "next" then
            self:_write(self._editor:recall(self.history, action))
            return
        elseif action == "complete" then
            self:_complete(step.line, step.repeated)
            return
        else
            return
        end
    end
end

function Interface:_listen(target, event, fn)
    self._listeners[#self._listeners + 1] = { target = target, event = event, fn = fn }
    target:on(event, fn)
end

--- Ask the terminal for bracketed pastes while the interface reads (pasted text is inserted as it is), as bash does.
function Interface:_bracketedPaste(on)
    if self.terminal and self.output ~= nil and self.output.isTTY == true then
        self.output:write(CSI.bracketedPaste(on))
    end
end

--- An interface reading lines from `input` (a stream with "data" / "end" events, like process.stdin), drawing on
--- `output`. Takes an options table (`input`, `output`, `completer`, `terminal`, `history`, `historySize`,
--- `removeHistoryDuplicates`, `prompt`, `crlfDelay`, `tabSize`) or the arguments.
function Interface.new(input, output, completer, terminal)
    return Interface._new(Interface, input, output, completer, terminal)
end

function Interface._new(class, input, output, completer, terminal)
    local history, historySize, removeHistoryDuplicates = nil, nil, false
    local prompt, crlfDelay, tabSize = DEFAULT_PROMPT, nil, DEFAULT_TAB_SIZE
    if type(input) == "table" and input.input ~= nil and getmetatable(input) == nil then
        local options = input
        output = options.output
        completer = options.completer
        terminal = options.terminal
        history = options.history
        historySize = options.historySize
        removeHistoryDuplicates = options.removeHistoryDuplicates == true
        if options.prompt ~= nil then prompt = options.prompt end
        crlfDelay = options.crlfDelay
        if options.tabSize ~= nil then tabSize = options.tabSize end
        input = options.input
    end
    if type(input) ~= "table" or type(input.on) ~= "function" then
        errors.raise(errors.invalidArgType("input", "a readable stream", input, 3))
    end
    if completer ~= nil and type(completer) ~= "function" then
        errors.raise(errors.invalidArgValue("completer", completer, nil, 3))
    end
    if historySize == nil then historySize = HISTORY_SIZE end
    if type(historySize) ~= "number" or historySize ~= historySize or historySize < 0 then
        errors.raise(errors.invalidArgValue("historySize", historySize, "must be a non-negative number", 3))
    end
    if terminal == nil and output ~= nil then terminal = output.isTTY == true end

    local self = setmetatable({ _events = {} }, class._meta)
    self.input = input
    self.output = output
    self.completer = completer
    self.history = history or {}
    self.historySize = historySize
    self.removeHistoryDuplicates = removeHistoryDuplicates
    self.crlfDelay = crlfDelay and math.max(MIN_CRLF_DELAY, crlfDelay) or MIN_CRLF_DELAY
    self.tabSize = tabSize
    self.terminal = terminal == true
    self.closed = false
    self.paused = false
    self.isCompletionEnabled = true
    self._editor = lineEditor.create({ prompt = prompt, tabSize = tabSize, crlfDelay = self.crlfDelay })
    self:_syncColumns()
    self._oldPrompt = ""
    self._listeners = {}

    if not self.terminal then
        self:_listen(input, "data", function(data)
            if self.paused then return end
            for _, line in ipairs(self._editor:lines(data)) do self:_onLine(line) end
        end)
        self:_listen(input, "end", function()
            local rest = self._editor:rest()
            if rest ~= "" then self:_onLine(rest) end
            self:close()
        end)
    else
        for _, listener in ipairs(inputListeners(input, function(item)
            -- process.stdin is shared with the shell: an interface that is paused does not take part.
            if self.paused or self.closed then return end
            -- A paste is inserted as it is (a Tab does not complete); its line endings accept lines.
            if item.type == keys.InputType.PASTE then self:_handle(self._editor:key(item.text, nil, false))
            else self:_handle(self._editor:press(item, self:_completes())) end
        end)) do
            self:_listen(input, listener[1], listener[2])
        end
        self:_listen(input, "end", function() self:close() end)
        if type(input.setRawMode) == "function" then input:setRawMode(true) end
        self:_bracketedPaste(true)
        if output ~= nil and type(output.on) == "function" then
            self:_listen(output, "resize", function()
                self:_syncColumns()
                self:_write(self._editor:refresh())
            end)
        end
    end

    if type(input.resume) == "function" then input:resume() end
    return self
end

--- Set the prompt.
function Interface:setPrompt(prompt)
    self._editor:setPrompt(prompt)
end

--- The prompt.
function Interface:getPrompt()
    return self._editor:getPrompt()
end

--- Show the prompt (and the line being edited); resumes a paused interface.
function Interface:prompt(preserveCursor)
    if self.closed then errors.raise(useAfterClose(2)) end
    if self.paused then self:resume() end
    if self.terminal then
        self:_syncColumns()
        self:_write(self._editor:prompt(preserveCursor == true))
    else
        self:_write(self:getPrompt())
    end
end

--- Show `query` and read one line: with a callback it returns at once and the callback gets the answer; without one
--- it blocks the process and returns the answer.
function Interface:question(query, options, callback)
    if type(options) == "function" then callback, options = options, nil end
    if self.closed then errors.raise(useAfterClose(2)) end
    if type(callback) == "function" then
        self:_ask(query, callback, nil)
        return nil
    end
    return self:_questionSync(query)
end

function Interface:_ask(query, callback, cancel)
    if self._questionCallback ~= nil then
        self:prompt()
        return
    end
    self._oldPrompt = self:getPrompt()
    self:setPrompt(query)
    self._questionCallback = callback
    self._questionCancel = cancel
    self:prompt()
end

--- question() without a callback: the process cannot wait in a nested event loop for the keys that edit a line, so it
--- reads one line from its input directly, as the TTY's line discipline edits it (cooked mode).
function Interface:_questionSync(query)
    local input = self.input
    if type(input.readSync) ~= "function" then
        errors.raise(errors.new("Error", "ERR_INVALID_STATE", "readline: question() needs a callback for this input", 3))
    end
    local paused = self.paused
    self:pause()
    local raw = input.isRaw == true
    if raw then input:setRawMode(false) end
    self:_write(query)
    local ok, line = pcall(input.readSync, input)
    if raw then input:setRawMode(true) end
    if not paused then self:resume() end
    if not ok then error(line, 0) end
    return (string.gsub(line or "", "\r?\n$", ""))
end

--- Pause input; a paused interface ignores input.
function Interface:pause()
    if self.paused then return self end
    if type(self.input.pause) == "function" then self.input:pause() end
    self:_bracketedPaste(false)
    self.paused = true
    self:emit("pause")
    return self
end

--- Resume input.
function Interface:resume()
    if not self.paused then return self end
    if type(self.input.resume) == "function" then self.input:resume() end
    self:_bracketedPaste(true)
    self.paused = false
    self:emit("resume")
    return self
end

--- Insert `data` as if typed, or simulate a key (`rl:write(nil, { ctrlKey = true, code = Key.KEY_U })`).
function Interface:write(data, key)
    if self.closed then errors.raise(useAfterClose(2)) end
    if self.paused then self:resume() end
    if self.terminal then
        self:_handle(self._editor:key(data, key, self:_completes()))
    elseif type(data) == "string" then
        for _, line in ipairs(self._editor:lines(data)) do self:_onLine(line) end
    end
end

--- Move below the line being edited and start a new, empty one (without emitting "line").
function Interface:clearLine()
    self:_write(self._editor:clearLine())
end

--- Where the cursor is, from the start of the prompt: `{ cols, rows }`, from 1.
function Interface:getCursorPos()
    return self._editor:getCursorPos()
end

--- Close: restores cooked mode, removes the input listeners, emits "close".
function Interface:close()
    if self.closed then return end
    self:pause()
    if self.terminal and type(self.input.setRawMode) == "function" then self.input:setRawMode(false) end
    for _, listener in ipairs(self._listeners) do
        if type(listener.target.off) == "function" then listener.target:off(listener.event, listener.fn) end
    end
    self._listeners = {}
    self.closed = true
    local cancel = self._questionCancel
    self._questionCallback = nil
    self._questionCancel = nil
    if cancel ~= nil then
        cancel(errors.new("AbortError", "ABORT_ERR", "The question was aborted, as the interface was closed"))
    end
    self:emit("close")
end

--- An interface (`Interface.new`).
function M.createInterface(input, output, completer, terminal)
    return Interface._new(Interface, input, output, completer, terminal)
end

-- readline/async needs Interface, so it is loaded when first asked for.
return setmetatable(M, {
    __index = function(_, key)
        if key == "async" then return require("readline/async") end
    end,
})
