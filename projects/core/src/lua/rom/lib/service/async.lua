-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `service/async`: `service`'s calls that wait for the service manager (start, stop, restart, reload) in a task
--- (JS's `service/promises`): the process's other tasks run meanwhile. The others are `service`'s.

local service = require("service")
local client = require("internal/service_client")
local validators = require("internal/validators")

local M = {}

for _, name in ipairs({ "register", "unregister", "list", "status", "enable", "disable", "logs", "ready", "current" }) do
    M[name] = service[name]
end

for _, op in ipairs({ "start", "stop", "restart", "reload" }) do
    M[op] = function(name)
        validators.validateString(name, "name")
        client.invokeAsync(op, name)
    end
end

return M
