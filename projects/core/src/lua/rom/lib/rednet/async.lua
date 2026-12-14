-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `rednet/async` (JS's `rednet/promises`): `send`, `broadcast`, `receive` and `lookup` wait in the calling task.

local core = require("internal/rednet")

return {
    send = core.send,
    broadcast = core.broadcast,
    receive = core.receive,
    lookup = core.lookup,
    host = core.host,
    unhost = core.unhost,
}
