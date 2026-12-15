-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- CC's own turtle programs in CraftOS (20.9): refuel burns one coal, tunnel 3 digs through the stone in front with
-- the pickaxe hand (3 wide, 2 high), go back 2 returns. Craftos_Test.Turtle_programs checks the world afterwards.

local function save(path, text)
    local file = assert(io.open(path, "w"))
    file:write(text)
    file:close()
end

save("/programs.lua", [=[
assert(shell.run("/rom/programs/turtle/refuel.lua"), "refuel")
assert(turtle.getFuelLevel() > 0, "refuel burnt no coal")
assert(turtle.getItemCount(1) == 1, "refuel burns one coal by default")
assert(shell.run("/rom/programs/turtle/tunnel.lua", "3"), "tunnel")
assert(shell.run("/rom/programs/turtle/go.lua", "back", "2"), "go")
print("programs ok")
]=])

local pipe = assert(io.popen("craftos -s /programs.lua 2>&1"))
local output = pipe:read("a")
local ok, how, code = pipe:close()
if not ok or not output:find("programs ok", 1, true) then
    error("craftos ended with " .. tostring(how) .. " " .. tostring(code) .. ": " .. output)
end
