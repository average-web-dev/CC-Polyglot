---@meta

---A pending websocket connection, as returned by HTTPAPI.websocket: it identifies the connection in the websocket_* events (their first argument is id) and can cancel it.
---@class WebsocketRequestHandle
---@field id number
local WebsocketRequestHandle = {}

---Cancel the connection attempt or, once connected, drop the connection at once, without a closing handshake (unlike close() of the websocket_success handle).
function WebsocketRequestHandle:close() end

---Wait until the connection is open or has failed, blocking the calling process: for languages whose programs wait without events (Lua's websocket.connect).
---@return WebsocketConnectOutcome
function WebsocketRequestHandle:await() end
