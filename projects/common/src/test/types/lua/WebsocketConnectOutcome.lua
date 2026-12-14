---@meta

---How a connection attempt ended, as await gives it.
---@class WebsocketConnectOutcome
---@field websocket? WebsocketHandle The open connection.
---@field error? string Why the connection failed, absent for an open one.
