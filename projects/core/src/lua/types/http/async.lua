-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta http/async

---`http` in a task (JS's fetch): the program's other tasks run while a request waits; closing the task aborts it.
---@class HttpAsyncModule
local http = {}

---`http.request`, waiting in the calling task.
---@param request string|HttpOptions
---@return string|HttpResponse|nil body
---@return integer|table|nil status
---@return table<string, string>|nil headers
---@return string|nil statusText
---@return { [1]: string, [2]: string }[]|nil rawheaders
function http.request(request) end

---The same as `http.parseContentType`.
---@param value string
---@return string|nil type
---@return string|table subtype
---@return table<string, string>|nil params
function http.parseContentType(value) end

return http
