-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `rednet`: message-style networking over `dgram` (rednet.ts in Lua; JS's wire messages, not CC: Tweaked's rednet).
---
---   rednet.on("message", function(m) … end)   every message that nobody `receive`s: { sender, message, protocol, distance }
---   rednet.host("chat", "lobby")              answer lookups for a protocol
---
--- Sending, receiving and lookups wait for the network: they are in `rednet/async` (`send`, `broadcast`, `receive`,
--- `lookup`). Messages that arrive before the first rednet call of a program are not kept.

local core = require("internal/rednet")
local validators = require("internal/validators")

local rednet = {}

rednet.host = core.host
rednet.unhost = core.unhost

--- Listen to the messages nobody `receive`s.
function rednet.on(event, listener)
    validators.validateOneOf(event, "event", { "message" })
    validators.validateFunction(listener, "listener")
    core.events():on(event, listener)
    core.refresh()
    return rednet
end

function rednet.off(event, listener)
    validators.validateOneOf(event, "event", { "message" })
    core.events():off(event, listener)
    core.refresh()
    return rednet
end

return rednet
