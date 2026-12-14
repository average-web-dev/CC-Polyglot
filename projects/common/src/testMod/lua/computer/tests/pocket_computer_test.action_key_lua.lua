-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of pocket_computer_test.action_key.ts: an action key reaches the Lua program that registered it.

local pocket = require("pocket")
local system = require("system")
local async = require("internal/async")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

pocket.registerAction(1, "Lights")

local actions = pocket.getActions()
eq(1, #actions, "one action")
eq(1, actions[1].action, "actions are numbered 1-4 in every language")
eq("Lights", actions[1].label)
eq(false, actions[1].fallback)
eq(true, actions[1].active)

-- The main chunk is a task: it waits for the press (system.once takes the callback second).
local action, label = async.await(2, system.once, "pocket_action")
eq("1 Lights", action .. " " .. label, "the key press")
eq(true, pocket.unregisterAction(1), "give the key up")
eq(0, #pocket.getActions())
