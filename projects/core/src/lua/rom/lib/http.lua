-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `http`: HTTP requests (20.L L6d, after LuaSocket's http.request, with lua-http's streams), Lua's form of fetch.
--- `request` blocks the program until the response is there; `http/async` waits in the calling task instead.
---
--- ```lua
--- local body, status, headers = assert(http.request("https://example.com/data.json"))
--- ```

local client = require("internal/http_client")

return {
    request = client.request,
    parseContentType = client.parseContentType,
}
