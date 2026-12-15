-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- A typical CC redstone script under `craftos -s` (20.9): it lights the lamp behind the computer, then waits with
-- `parallel` for a signal in front (Craftos_Test.Redstone_and_parallel places a redstone block there) or a timeout,
-- counting ticks in the meantime, and turns the lamp off again.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/lamp.lua", [=[
rs.setOutput("back", true)
assert(rs.getOutput("back"), "the lamp's output")

local strength, ticks = nil, 0
parallel.waitForAny(
    function()
        repeat os.pullEvent("redstone") until rs.getInput("front")
        strength = rs.getAnalogInput("front")
    end,
    function() sleep(30) end,
    function() while true do sleep(0.05) ticks = ticks + 1 end end
)
assert(strength == 15, "a redstone block gives 15, got " .. tostring(strength))
assert(ticks > 0, "the other function ran meanwhile")

local results = {}
parallel.waitForAll(
    function() sleep(0.1) results[#results + 1] = "slow" end,
    function() results[#results + 1] = "fast" end
)
assert(table.concat(results, ",") == "fast,slow", "waitForAll: " .. table.concat(results, ","))

rs.setOutput("back", false)
print("lamp ok")
]=])

local pipe = assert(io.popen("craftos -s /lamp.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("lamp ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
