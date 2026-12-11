-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Blocking calls in coroutines run at the same time: each yields until its operation is done.
local results = {}
parallel.waitForAll(
    function() results[1] = conformance.delay("a") end,
    function() results[2] = conformance.delay("b") end)
reply(results)
