---@meta

---A pending HTTP request, as returned by HTTPAPI.request: it identifies the request in the http_success / http_failure events (their first argument is id) and can abort it.
---@class HttpRequestHandle
---@field id number
local HttpRequestHandle = {}

---Abort the request, if it has not finished yet: the connection is closed, the request no longer counts towards the limit of ongoing requests and no http_success / http_failure event is queued for it.
---@return boolean
function HttpRequestHandle:abort() end

---Wait until the request has finished, blocking the calling process: for languages whose programs wait without events (Lua's http.request).
---@return HttpOutcome
function HttpRequestHandle:await() end
