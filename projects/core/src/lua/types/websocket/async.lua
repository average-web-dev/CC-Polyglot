-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta websocket/async

---`websocket` in a task: one task can receive while another sends; the connection's waits yield the task.
---@class WebsocketAsyncModule
local websocket = {}

---`websocket.connect`, waiting in the calling task; the connection's `receive` and `close` wait in their task too.
---@param url string
---@param options? WebSocketOptions
---@return WebSocketConnection|nil
---@return table|nil err
function websocket.connect(url, options) end

return websocket
