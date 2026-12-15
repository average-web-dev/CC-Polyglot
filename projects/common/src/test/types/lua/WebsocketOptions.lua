---@meta

---The options-object form of websocket's arguments.
---@class WebsocketOptions
---@field url string The WebSocket URL to connect to.
---@field headers? table<string, string> Additional headers for the handshake request.
---@field timeout? number The connection timeout, in seconds.
---@field queue? boolean Keep received messages for receive() / tryReceive() of the connected handle (the last 256), for programs that do not listen to websocket_message events (Lua's websocket). The events are queued as well.
