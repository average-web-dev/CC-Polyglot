-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `http/async`: `http.request` waiting in the calling task (JS's fetch), so the program's other tasks run meanwhile;
--- closing the task aborts the request.

local client = require("internal/http_client")

return {
    request = client.requestAsync,
    parseContentType = client.parseContentType,
}
