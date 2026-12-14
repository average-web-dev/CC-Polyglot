-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `redstone`: the computer's redstone signals (redstone.ts in Lua), around the native `internal/redstone`. Bundled
--- cables take their channels as a table keyed by dye id (white 0 … black 15, Minecraft's ids, not positions):
--- `redstone.setBundledOutput("back", { [14] = true })` turns red on.

local native = require("internal/redstone")
local validators = require("internal/validators")

local redstone = {}

for _, name in ipairs({
    "getSides", "setOutput", "getOutput", "getInput", "setAnalogOutput", "setAnalogueOutput", "getAnalogOutput",
    "getAnalogueOutput", "getAnalogInput", "getAnalogueInput", "setAllBundledOutput",
}) do
    redstone[name] = native[name]
end

--- The native reads channels as a map keyed by dye: a Lua table keyed 1..n would reach it as a list, so the keys go as
--- strings, as JS's object keys do.
function redstone.setBundledOutput(side, states)
    validators.validateTable(states, "states")
    local keyed = {}
    for key, value in pairs(states) do
        keyed[type(key) == "number" and string.format("%d", key) or key] = value
    end
    return native.setBundledOutput(side, keyed)
end

--- Every channel's state, keyed by dye id (0–15).
local function byDye(states)
    local out = {}
    for key, value in pairs(states) do out[tonumber(key) or key] = value end
    return out
end

function redstone.getBundledOutput(side) return byDye(native.getBundledOutput(side)) end
function redstone.getBundledInput(side) return byDye(native.getBundledInput(side)) end

return redstone
