-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta readline/async

---readline's interfaces with a question() that waits in the task (JS's `readline/promises`).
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

return readlineAsync
