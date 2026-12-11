---@meta

---A http response.
---@class HttpResponseHandle: ReadHandle
local HttpResponseHandle = {}

---Returns the response code and response message returned by the server.
---@return HttpStatus
function HttpResponseHandle:getResponseCode() end

---Get an object containing the response's headers, in a format similar to that required by HTTPAPI.request.
---@return table<string, string>
function HttpResponseHandle:getResponseHeaders() end
