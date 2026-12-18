-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `rednet`: message-style networking over modems (rednet.ts in Lua), in CC: Tweaked's wire format and CC's form:
--- CraftOS computers and JS programs understand it.
---
---   local sender, message, protocol = rednet.receive("chat", 5)     -- nil after 5 seconds
---   rednet.send(12, "hello", "chat")
---   rednet.on("message", function(sender, message, protocol, distance) … end)   what nobody `receive`s
---   rednet.host("chat", "lobby")                                    answer lookups for a protocol
---
--- Sending, receiving and lookups wait for the network in the calling task (the process's other tasks run meanwhile);
--- `rednet/async` has the same functions. Messages that arrive before the first rednet call of a program are not kept.

local core = require("internal/rednet")
local validators = require("internal/validators")

local rednet = {}

rednet.CHANNEL_BROADCAST = core.CHANNEL_BROADCAST
rednet.CHANNEL_REPEAT = core.CHANNEL_REPEAT
rednet.MAX_ID_CHANNELS = core.MAX_ID_CHANNELS
rednet.send = core.send
rednet.broadcast = core.broadcast
rednet.receive = core.receive
rednet.lookup = core.lookup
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
