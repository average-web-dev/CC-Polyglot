-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of turtle_test.mining_tool_slot.ts: slots count from 1 in Lua, the overloads of isMiningTool take a
-- slot or a side, wrong slots fail with Node-style codes; turtle/async lets other tasks run.

local turtle = require("turtle")

local function eq(expected, actual, message)
    if expected ~= actual then
        error((message and message .. ": " or "") .. "expected " .. tostring(expected) .. ", got " .. tostring(actual), 2)
    end
end

local function codeOf(fn, ...)
    local ok, err = pcall(fn, ...)
    if ok then return "no error" end
    return type(err) == "table" and err.code or tostring(err)
end

eq(true, turtle.isMiningTool(1), "a pickaxe in slot 1")
eq(false, turtle.isMiningTool(2), "an axe in slot 2")
eq(false, turtle.isMiningTool(3), "slot 3 is empty")
eq(false, turtle.isMiningTool("left"), "nothing equipped")

eq("ERR_OUT_OF_RANGE", codeOf(turtle.isMiningTool, 0), "slot 0")
eq("ERR_OUT_OF_RANGE", codeOf(turtle.isMiningTool, 17), "slot 17")
eq("ERR_OUT_OF_RANGE", codeOf(turtle.isMiningTool, 1.5), "slot 1.5")
eq("ERR_INVALID_ARG_TYPE", codeOf(turtle.isMiningTool, true), "a boolean")

turtle.select(1)
eq(1, turtle.getSelectedSlot(), "the first slot is 1")
eq("minecraft:iron_pickaxe", turtle.getItemDetail(1).name, "slot 1 holds the pickaxe")
eq(1, turtle.getItemCount())
eq(0, turtle.getItemCount(3))
eq(9, turtle.getInventorySize(), "a normal turtle has 9 slots")
turtle.select(9)
eq(9, turtle.getSelectedSlot(), "the last slot is 9")
eq("ERR_OUT_OF_RANGE", codeOf(turtle.select, 10), "slot 10 is out of range")
local ok, err = pcall(turtle.select, 10)
assert(tostring(err.message or err):find("<= 9", 1, true), tostring(err.message or err))
turtle.select(1)

-- The energy helpers check their amount before they move anything.
eq("ERR_OUT_OF_RANGE", codeOf(turtle.absorbUntil, "front", -1))
eq(0, turtle.transferUntil("front", 0), "nothing to move")
eq("table", type(turtle.getBurner()), "the burner")

-- turtle/async: a command waits in its task, the process's other tasks go on meanwhile.
local async = require("internal/async")
local turtleAsync = require("turtle/async")
local order = {}
local turning = async.run(function()
    order[#order + 1] = "start"
    turtleAsync.turnLeft()
    order[#order + 1] = "turned"
end)
-- Once the turn started, this task runs on within the same tick (an immediate, no timer); a call that parked the
-- whole process would come back only after the turn.
while order[1] ~= "start" do async.await(1, require("timer").immediate) end
order[#order + 1] = "meanwhile"
async.await(turning)
eq("start,meanwhile,turned", table.concat(order, ","), "the other task ran while the turtle turned")
turtleAsync.turnRight()
eq(true, turtleAsync.isMiningTool(1), "async slots count from 1 too")
eq("ERR_OUT_OF_RANGE", codeOf(turtleAsync.select, 17), "async errors are raised in the task")
