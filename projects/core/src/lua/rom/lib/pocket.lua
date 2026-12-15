-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `pocket`: the pocket computer (pocket.ts in Lua), around the native `internal/pocket`: modules, energy, facing
--- and the action keys.

local native = require("internal/pocket")

local pocket = {}
for _, name in ipairs({ "equipModule", "getActions", "getEnergy", "getEnergyCapacity", "getFacing", "getModules",
    "registerAction", "unequipModule", "unregisterAction" }) do
    pocket[name] = native[name]
end

return pocket
