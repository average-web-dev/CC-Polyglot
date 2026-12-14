---@meta

---A websocket, which can be used to send and receive messages with a web server.
---@class WebsocketHandle
---@field id number
local WebsocketHandle = {}

---Wait for a message from the server.
---@param timeout? number
---@return WebsocketReceiveResult
function WebsocketHandle:receive(timeout) end

---Send a websocket message to the connected server.
---@param message string
---@param binary? boolean
function WebsocketHandle:send(message, binary) end

---Close this websocket: send a close frame to the server and wait for its answer.
---@param code? number
---@param reason? string
function WebsocketHandle:close(code, reason) end

---Get an object containing the headers from the handshake response, in a format similar to that required by HTTPAPI.request.
---@return table[]
function WebsocketHandle:getResponseHeaders() end

---The oldest received message kept for this connection, without waiting: for connections opened with the queue option (Lua's websocket/async waits for the events and then takes the message here).
---@return WebsocketReceiveResult|nil
function WebsocketHandle:tryReceive() end

---How the connection ended: what its websocket_closed event says.
---@return WebsocketCloseStatus|nil
function WebsocketHandle:getCloseStatus() end
