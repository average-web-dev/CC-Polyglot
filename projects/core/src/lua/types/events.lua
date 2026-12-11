-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta events

---Node's EventEmitter. The module holds the class `EventEmitter` and the helpers `once` and `on`, which wait in a task.
---@class EventsModule
---@field defaultMaxListeners integer The listener limit of new emitters (10).
---@field errorMonitor table Listeners of this key see every "error" first, without handling it.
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

---Add a listener (`on`).
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:addListener(event, listener) end

---Add a listener before the others.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:prependListener(event, listener) end

---Add a listener for the next event only.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:once(event, listener) end

---Add a listener for the next event only, before the others.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:prependOnceListener(event, listener) end

---Remove a listener.
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:off(event, listener) end

---Remove a listener (`off`).
---@param event any
---@param listener fun(...: any)
---@return events.EventEmitter self
function EventEmitter:removeListener(event, listener) end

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

---The listeners of an event.
---@param event any
---@return function[]
function EventEmitter:listeners(event) end

---The events that have listeners.
---@return any[]
function EventEmitter:eventNames() end

---Set the listener limit.
---@param n integer
---@return events.EventEmitter self
function EventEmitter:setMaxListeners(n) end

---The listener limit.
---@return integer
function EventEmitter:getMaxListeners() end

---What the helpers need of an emitter: `on` and `off` (or `removeListener`).
---@class EmitterLike
local EmitterLike = {}

---@param event any
---@param listener fun(...: any)
function EmitterLike:on(event, listener) end

---@param event any
---@param listener fun(...: any)
function EmitterLike:off(event, listener) end

---@param event any
---@param listener fun(...: any)
function EmitterLike:removeListener(event, listener) end

---An iterator over the events of an emitter (`events.on`): each step waits for the next one, its arguments as a
---list with `n`; nil once closed.
---@class EventIterator
---@overload fun(): table|nil
local EventIterator = {}

---Stop: remove the listeners, end the loop.
function EventIterator:close() end

---Wait in a task for the next `event` of `emitter`; its arguments. Raises the error if the emitter emits "error"
---first (unless `event` is "error").
---@param emitter EmitterLike
---@param event any
---@return any ...
function events.once(emitter, event) end

---An iterator over every `event` of `emitter` from now on, for a task: `for args in events.on(e, "data") do`, each
---`args` the event's arguments (a list with `n`). It ends with `:close()` or when its task is closed while it waits;
---an "error" of the emitter is raised by the next step. Leaving the loop with `break` does not close it (Lua has no
---to-be-closed variables): call `:close()`.
---@param emitter EmitterLike
---@param event any
---@return EventIterator
function events.on(emitter, event) end

---The listeners of `event` on `emitter`.
---@param emitter events.EventEmitter
---@param event any
---@return function[]
function events.getEventListeners(emitter, event) end

---The listener limit of `emitter`.
---@param emitter events.EventEmitter
---@return integer
function events.getMaxListeners(emitter) end

---Set the listener limit of the emitters, or with none, the default for new emitters.
---@param n? integer
---@param ... events.EventEmitter
function events.setMaxListeners(n, ...) end

---Node's deprecated `events.listenerCount(emitter, event)`; use `emitter:listenerCount(event)`.
---@param emitter events.EventEmitter
---@param event any
---@return integer
function events.listenerCount(emitter, event) end

return events
