-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `pocket`: the pocket computer (pocket.ts in Lua), around the native `internal/pocket`: upgrades, facing and the
--- action keys.

local native = require("internal/pocket")

local pocket = {}
for _, name in ipairs({ "equip", "getActions", "getFacing", "registerAction", "unequip", "unregisterAction" }) do
    pocket[name] = native[name]
end

return pocket
