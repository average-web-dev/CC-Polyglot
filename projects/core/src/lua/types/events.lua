-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta events

---A small emitter, as luvit's `Emitter` (Node's EventEmitter trimmed to Lua's form): `on`, `once`, `off`, `emit`,
---`listenerCount`, `removeAllListeners`. The module holds the class `EventEmitter` and the helpers `once` and `on`,
---which wait in a task.
---@class EventsModule
---@field EventEmitter events.EventEmitter The class.
local events = {}

---An emitter of named events: listeners run synchronously, in the order they were added, with the emitted arguments.
---A subclass is `setmetatable(Class, { __index = EventEmitter })`.
---@class events.EventEmitter
local EventEmitter = {}

---A new emitter.
---@return events.EventEmitter
function EventEmitter.new() end

---Add a listener.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:on(event, listener) end

---Add a listener for the next event only.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:once(event, listener) end

---Remove a listener.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:off(event, listener) end

---Remove the listeners of an event, or of every event.
---@param event? any
---@return events.EventEmitter self
function EventEmitter:removeAllListeners(event) end

---Call the listeners of `event`; whether there were any. An "error" nobody listens to is raised.
---@param event any
---@param ... any
---@return boolean
function EventEmitter:emit(event, ...) end

---The number of listeners of an event.
---@param event any
---@return integer
function EventEmitter:listenerCount(event) end

---What the helpers need of an emitter: `on` and `off`.
---@class EmitterLike
local EmitterLike = {}

---@param event any
---@param listener fun(...: any)
function EmitterLike:on(event, listener) end

---@param event any
---@param listener fun(...: any)
function EmitterLike:off(event, listener) end

---An iterator over the events of an emitter (`events.on`): each step waits for the next one, its arguments as a
---list with `n`; nil once closed.
---@class EventIterator
---@overload fun(): table|nil
local EventIterator = {}

---Stop: remove the listeners, end the loop.
function EventIterator:close() end

---How long the helpers wait.
---@class EventWaitOptions
---@field timeout? number The most milliseconds to wait for an event.

---Wait in a task for the next `event` of `emitter`; its arguments, or nil and an `ERR_TIMEOUT` error once
---`options.timeout` milliseconds passed. Raises the error if the emitter emits "error" first (unless `event` is
---"error").
---@param emitter EmitterLike
---@param event any
---@param options? EventWaitOptions
---@return any ...
function events.once(emitter, event, options) end

---An iterator over every `event` of `emitter` from now on, for a task: `for args in events.on(e, "data") do`, each
---`args` the event's arguments (a list with `n`). It ends with `:close()` or when its task is closed while it waits;
---an "error" of the emitter is raised by the next step. Leaving the loop with `break` does not close it (Lua has no
---to-be-closed variables): call `:close()`. With `options.timeout`, a wait longer than that many milliseconds closes it.
---@param emitter EmitterLike
---@param event any
---@param options? EventWaitOptions
---@return EventIterator
function events.on(emitter, event, options) end

return events
