---@meta

---A pending websocket connection, as returned by HTTPAPI.websocket: it identifies the connection in the websocket_* events (their first argument is id) and can cancel it.
---@class WebsocketRequestHandle
---@field id number
local WebsocketRequestHandle = {}

---Cancel the connection attempt or, once connected, drop the connection at once, without a closing handshake (unlike close() of the websocket_success handle).
function WebsocketRequestHandle:close() end
