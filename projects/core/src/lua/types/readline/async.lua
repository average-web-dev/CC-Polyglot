-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta readline/async

---readline's forms that wait in the task (JS's `readline/promises`): `readline` and interfaces whose question() waits.
---@class ReadlineAsyncModule
---@field Interface readline/async.Interface The class of these interfaces.
local readlineAsync = {}

---A readline interface whose question() waits in the task.
---@class readline/async.Interface: readline.Interface
local Interface = {}

---An interface reading from `input` (an options table, or the arguments).
---@param input InterfaceOptions|tty.ReadStream|table
---@param output? tty.WriteStream|table
---@param completer? Completer
---@param terminal? boolean
---@return readline/async.Interface
function Interface.new(input, output, completer, terminal) end

---Show `query` and wait in the task for the next line; raises an AbortError if the interface is closed meanwhile.
---@param query string
---@param options? table
---@return string
function Interface:question(query, options) end

---An interface (`Interface.new`).
---@param input InterfaceOptions|tty.ReadStream|table
---@param output? tty.WriteStream|table
---@param completer? Completer
---@param terminal? boolean
---@return readline/async.Interface
function readlineAsync.createInterface(input, output, completer, terminal) end

---readline.readline, waiting in the task: the process's other tasks go on while the line is typed. The line, or nil
---and an error (`code` "EOF" or "ABORT").
---@param prompt? string
---@param options? ReadlineOptions
---@return string|nil line
---@return table|nil err
function readlineAsync.readline(prompt, options) end

return readlineAsync
