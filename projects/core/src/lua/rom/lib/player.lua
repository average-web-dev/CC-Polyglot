-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `player`: the player carrying the pocket computer (player.ts in Lua), around the native `internal/player`: their
--- items, what they look at, their state, and acting as them.

local native = require("internal/player")

local player = {}
for _, name in ipairs({ "chargeItem", "clearGrid", "craft", "dischargeItem", "dropItem", "fromGrid",
    "getContainerItemDetail", "getGrid", "getHands", "getItemDetail", "getState", "inspect", "isAutoCharge", "list",
    "listContainer", "moveItem", "pullFromContainer", "pushToContainer", "setAutoCharge", "size", "swapItems",
    "toGrid", "use" }) do
    player[name] = native[name]
end

return player
