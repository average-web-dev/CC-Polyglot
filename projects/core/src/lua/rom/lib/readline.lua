-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `readline`: line input with editing, history and Tab completion on a terminal stream (readline.ts in Lua's form,
--- L7 M2). The line editor is Java's (`internal/lineeditor`, shared with JS); this module keeps the streams, events,
--- the history list and the completer.
---
--- ```lua
--- local name, err = readline.readline("Name? ")  -- blocks the process; nil, err at the end of input
--- local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
--- rl:on("line", function(line) … end) rl:prompt() -- the program keeps running until rl:close()
--- ```
---
--- `readline/async` has the forms that wait in the task. Positions count from 1 (Q25): `cursorTo(stream, 1)` is the
--- first column, `rl.cursor` the first character is 1.

local events = require("events")
local errors = require("internal/errors")
local keys = require("internal/keys")
local CSI = require("internal/csi")
local inspect = require("internal/inspect")
local stream = require("internal/stream")
local lineEditor = require("internal/lineeditor")
local timers = require("internal/timer")
local validators = require("internal/validators")
local term = require("term")

local EventEmitter = events.EventEmitter
local M = {}

local HISTORY_SIZE = 30
local DEFAULT_PROMPT = "> "
local DEFAULT_TAB_SIZE = 8
local MIN_CRLF_DELAY = 100
-- How many lines readline.readline's own history and a history journal keep.
local READLINE_HISTORY_SIZE = 100

-- ── Cursor helpers ──────────────────────────────────────────────────────────────

local function isNaN(value)
    return type(value) == "number" and value ~= value
end

--- Move the cursor of `stream` to column `x` (from 1), and row `y` (from 1) if given.
function M.cursorTo(output, x, y)
    if isNaN(x) then errors.raise(errors.invalidArgValue("x", x, nil, 2)) end
    if isNaN(y) then errors.raise(errors.invalidArgValue("y", y, nil, 2)) end
    if output == nil or (type(x) ~= "number" and type(y) ~= "number") then return true end
    return output:write(CSI.cursorTo(x, y))
end

--- Move the cursor of `stream` by `dx` columns and `dy` rows.
function M.moveCursor(output, dx, dy)
    if output == nil or ((dx or 0) == 0 and (dy or 0) == 0) then return true end
    return output:write(CSI.moveCursor(dx or 0, dy or 0))
end

--- Clear the line of `stream`: left of the cursor (dir < 0), right of it (dir > 0) or all of it (0).
function M.clearLine(output, dir)
    if output == nil then return true end
    return output:write(CSI.clearLine(dir))
end

--- Clear `stream` from the cursor down.
function M.clearScreenDown(output)
    if output == nil then return true end
    return output:write(CSI.clearScreenDown)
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
    if self._reading ~= nil then
        self._reading.line = line
        return
    end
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
            -- The rest of typed text after its line ending: a blocking read keeps it for the next one.
            if self._reading ~= nil then
                self._pending = step.rest
                return
            end
            step = self._editor:type(step.rest)
        elseif action == "interrupt" then
            if self._reading ~= nil then self._reading.ending = "ABORT"
            elseif self:listenerCount("SIGINT") > 0 then self:emit("SIGINT")
            else self:close() end
            return
        elseif action == "close" then
            if self._reading ~= nil then self._reading.ending = "EOF" else self:close() end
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
    local manual = false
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
        -- readline.readline's interface: it only reads blocking, so it never listens to its input.
        manual = options._manual == true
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

    if manual then
        self.paused = true
        return self
    end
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

--- Show `query` and read one line, blocking the process: the line, or nil and an error (`code` "EOF" at the end of
--- input, "ABORT" on Ctrl+C in a program that handles SIGINT).
function Interface:question(query, options)
    if self.closed then errors.raise(useAfterClose(2)) end
    validators.validateString(query, "query")
    if options ~= nil then validators.validateTable(options, "options") end
    return self:_readBlocking(query, nil)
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

-- ── Blocking reads ──────────────────────────────────────────────────────────────

local function readError(code, message)
    return errors.new("Error", code, message, 1)
end

--- Ctrl+C while a line is read: a program that handles SIGINT gets ABORT; any other gets the signal, as from a cooked
--- terminal.
local function interrupted()
    if process.listenerCount("SIGINT") == 0 then process.kill(process.pid, "SIGINT") end
    return readError("ABORT", "The line was interrupted")
end
M._interrupted = interrupted

function Interface:_readTerminal(reader, query, default)
    local input = self.input
    local raw = input.isRaw == true
    if not raw then input:setRawMode(true) end
    self:_bracketedPaste(true)
    local state = {}
    self._reading = state
    local oldPrompt = self:getPrompt()
    self:setPrompt(query)
    self:_syncColumns()
    self:_write(self._editor:prompt(false))
    local ok, failure = pcall(function()
        if default ~= nil and default ~= "" then self:_handle(self._editor:key(default, nil, false)) end
        local pending = self._pending
        self._pending = nil
        if pending ~= nil and pending ~= "" then self:_handle(self._editor:type(pending)) end
        while state.line == nil and state.ending == nil do
            local item = reader:readInput()
            if item == nil then
                state.ending = "EOF"
            elseif item.type == keys.InputType.KEY_DOWN then
                if not keys.isModifierKey(item.code) then self:_handle(self._editor:press(item, self:_completes())) end
            elseif item.type == keys.InputType.PASTE then
                self:_handle(self._editor:key(item.text, nil, false))
            end
        end
        if state.ending ~= nil then self:clearLine() end
    end)
    self._reading = nil
    self:setPrompt(oldPrompt)
    self:_bracketedPaste(false)
    if not raw then input:setRawMode(false) end
    if not ok then error(failure, 0) end
    return state.line, state.ending
end

--- Read one line blocking the process: the keys come straight from the input, as the loop does not run meanwhile
--- (the interface's listeners are paused). The line, or nil and an EOF / ABORT error.
function Interface:_readBlocking(query, default)
    local input = self.input
    if type(input.readRawSync) ~= "function" then
        errors.raise(errors.new("Error", "ERR_INVALID_STATE",
            "readline: this input cannot be read blocking; readline/async's forms wait for it", 3))
    end
    if self._reader == nil then self._reader = term.Term.new({ stdin = input, stdout = self.output }) end
    local paused = self.paused
    self:pause()
    local ok, line, ending
    if self.terminal then
        ok, line, ending = pcall(self._readTerminal, self, self._reader, query, default)
    else
        self:_write(query)
        ok, line = pcall(self._reader.readLine, self._reader)
        if ok and line == nil then ending = "EOF" end
    end
    if not paused then self:resume() end
    if not ok then error(line, 0) end
    if ending == "ABORT" then return nil, interrupted() end
    if ending == "EOF" then return nil, readError("EOF", "The input ended") end
    return line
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

-- ── readline.readline ───────────────────────────────────────────────────────────

-- readline.readline's own history (newest first), used without a `history` option.
local ownHistory = {}
-- The interface readline.readline reads process.stdin with (made when first used; typed-ahead text stays in it).
local shared = nil

--- Check readline.readline's arguments: the history list to use, and the journal behind it (a `storage` journal's
--- name as `history`) or nil.
function M._readOptions(prompt, options)
    validators.validateString(prompt, "prompt")
    if options == nil then return ownHistory, nil end
    validators.validateTable(options, "options")
    if options.complete ~= nil then validators.validateFunction(options.complete, "options.complete") end
    if options.default ~= nil then validators.validateString(options.default, "options.default") end
    local history = options.history
    if history == nil then return ownHistory, nil end
    if type(history) == "table" then return history, nil end
    if type(history) ~= "string" then
        errors.raise(errors.invalidArgType("options.history", { "table", "string" }, history, 3))
    end
    local journal = require("storage").journal(history, { limit = READLINE_HISTORY_SIZE })
    -- A history that cannot be read starts empty: it must not keep a program from reading its line.
    local entries = journal:read() or {}
    local list = {}
    for i = #entries, 1, -1 do list[#list + 1] = entries[i] end
    return list, journal
end

--- After a line was read with `history` as the list: a line it gained goes into the journal too.
function M._remember(list, journal, newest, line)
    if journal ~= nil and line ~= nil and list[1] == line and newest ~= line then journal:append(line) end
end

--- Read one line from process.stdin, edited on process.stdout, blocking the process. `options`: `history` (a list,
--- newest first, or a `storage` journal's name; readline's own history otherwise), `complete(text)` (the candidates,
--- and optionally the part of `text` they complete), `default` (the text to start with). The line, or nil and an
--- error (`code` "EOF" at the end of input, "ABORT" on Ctrl+C in a program that handles SIGINT).
function M.readline(prompt, options)
    local list, journal = M._readOptions(prompt or "", options)
    if shared == nil then
        shared = Interface._new(Interface, { input = process.stdin, output = process.stdout, _manual = true })
    end
    shared.history = list
    shared.historySize = READLINE_HISTORY_SIZE
    shared.completer = options and options.complete
    local newest = list[1]
    local ok, line, err = pcall(shared._readBlocking, shared, prompt or "", options and options.default)
    shared.history = ownHistory
    shared.completer = nil
    if not ok then error(line, 0) end
    M._remember(list, journal, newest, line)
    return line, err
end

--- Add `line` to readline.readline's own history (an empty line or the newest entry again is skipped).
function M.addHistory(line)
    validators.validateString(line, "line")
    if line == "" or ownHistory[1] == line then return end
    table.insert(ownHistory, 1, line)
    for i = #ownHistory, READLINE_HISTORY_SIZE + 1, -1 do ownHistory[i] = nil end
end

--- A copy of readline.readline's own history, newest first.
function M.history()
    local copy = {}
    for i, line in ipairs(ownHistory) do copy[i] = line end
    return copy
end

-- readline/async needs Interface, so it is loaded when first asked for.
return setmetatable(M, {
    __index = function(_, key)
        if key == "async" then return require("readline/async") end
    end,
})
