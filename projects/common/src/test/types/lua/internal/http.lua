---@meta internal/http

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---Placeholder description, please ignore.
---@class HTTPAPI
local http = {}

---Make an HTTP request to a website, returning once it has been queued.
---@param options HttpRequestOptions
---@return HttpRequestHandle
function http.request(options) end

---Make an HTTP request to a website, as request with the URL, body, headers and binary flag as arguments: GET, or POST with a body.
---@param url string
---@param body? string|nil
---@param headers? table<string, string>|nil
---@param binary? boolean
---@return HttpRequestHandle
function http.request(url, body, headers, binary) end

---Check whether a URL may be requested, without making the request.
---@param address string
---@return boolean
function http.checkURL(address) end

---Open a WebSocket connection to a given URL, returning once it has been queued.
---@param options WebsocketOptions
---@return WebsocketRequestHandle
function http.websocket(options) end

---Open a WebSocket connection, as websocket with the URL and headers as arguments.
---@param url string
---@param headers? table<string, string>|nil
---@return WebsocketRequestHandle
function http.websocket(url, headers) end

return http
