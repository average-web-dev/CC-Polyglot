-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `player`: the player carrying the pocket computer (player.ts in Lua), around the native `internal/player`: their
--- items, what they look at, their state, and acting as them.

local native = require("internal/player")

local player = {}
for _, name in ipairs({ "dropItem", "getContainerItemDetail", "getHands", "getItemDetail", "getState", "inspect",
    "list", "listContainer", "moveItem", "pullFromContainer", "pushToContainer", "size", "swapItems", "use" }) do
    player[name] = native[name]
end

return player
