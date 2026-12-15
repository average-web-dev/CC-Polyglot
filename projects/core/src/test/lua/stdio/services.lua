-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/services.ts: Lua's `service` as a client of the JS service manager in the root process, Lua
-- programs as services (stop and reload listeners, ready, current), and `service/async`.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local fs = require("fs")
local json = require("json")
local system = require("system")
local async = require("internal/async")
local service = require("service")
local serviceAsync = require("service/async")

local function sleep(ticks) async.sleep(ticks * 50) end

local function waitFor(done, ticks)
    for _ = 1, ticks or 100 do
        if done() then return true end
        sleep(1)
    end
    return done()
end

local function has(list, wanted)
    for _, item in ipairs(list) do if item == wanted then return true end end
    return false
end

local function message(fn, ...)
    local passed, err = pcall(fn, ...)
    if passed then return "" end
    return type(err) == "table" and err.message or tostring(err)
end

fs.mkdirSync("/srv", { recursive = true })

-- A Lua service that logs, answers reload and saves on stop (waiting in its stop listener).
fs.writeFileSync("/srv/beacon.lua", [[
local service = require("service")
local fs = require("fs")
local async = require("internal/async")
print("beacon up as " .. tostring(service.current()))
process.stderr:write("to stderr\n")
service.on("reload", function() print("reloaded") end)
service.on("stop", function()
    async.sleep(50)
    fs.writeFileSync("/srv/saved", "yes")
end)
require("timer").every(1000, function() end)
]])

eq(service.register({ name = "beacon", exec = { "/srv/beacon.lua" }, description = "A beacon" }), "beacon")
local unit = json.decode(fs.readFileSync("/etc/services/beacon.json", "utf8"))
eq(unit.enabled, true, "registered units are enabled")
eq(unit.exec[1], "/srv/beacon.lua")

eq(service.status("beacon").state, "inactive")
service.start("beacon")
local status = service.status("beacon")
eq(status.state, "running")
eq(type(status.pid), "number")
eq(status.description, "A beacon")
eq(status.unit.restart, "no", "defaults are filled in")
eq(system.process(status.pid).service, "beacon", "ps shows the service")

ok(waitFor(function() return has(service.logs("beacon"), "to stderr") end), "stdout and stderr go to the log")
ok(has(service.logs("beacon"), "beacon up as beacon"), "service.current(): " .. table.concat(service.logs("beacon"), "|"))
eq(#service.logs("beacon", 1), 1)

service.reload("beacon")
ok(waitFor(function() return has(service.logs("beacon"), "reloaded") end), "reload sends SIGHUP")
eq(service.status("beacon").state, "running", "reload does not end it")

local pid = status.pid
serviceAsync.restart("beacon")
eq(service.status("beacon").state, "running")
ok(service.status("beacon").pid ~= pid, "restart starts a new process")
eq(fs.readFileSync("/srv/saved", "utf8"), "yes", "the stop listeners ran, waiting")
fs.rmSync("/srv/saved")
local function ups()
    local n = 0
    for _, line in ipairs(service.logs("beacon")) do
        if string.sub(line, 1, 9) == "beacon up" then n = n + 1 end
    end
    return n
end
ok(waitFor(function() return ups() >= 2 end), "the restarted beacon is up")

-- Another task of this process runs while service/async waits for the manager.
local order = {}
local task = async.run(function()
    serviceAsync.stop("beacon")
    order[#order + 1] = "stopped"
end)
order[#order + 1] = "meanwhile"
async.await(task)
eq(table.concat(order, ","), "meanwhile,stopped")
eq(service.status("beacon").state, "inactive")
eq(service.status("beacon").pid, nil)
eq(fs.readFileSync("/srv/saved", "utf8"), "yes", "stop ran the stop listeners before the end")

-- reload needs a SIGHUP listener; a JS service from Lua.
fs.writeFileSync("/srv/plain.js", "setInterval(() => {}, 1000);")
service.register({ name = "plain", exec = "/srv/plain.js", enabled = false })
eq(service.status("plain").enabled, false)
service.start("plain")
eq(message(service.reload, "plain"), "plain does not support reload")
service.stop("plain")

-- type 'notify': start returns once the Lua service called ready().
fs.writeFileSync("/srv/slow.lua", [[
require("timer").after(100, function()
    require("fs").writeFileSync("/srv/ready", "yes")
    require("service").ready()
end)
require("timer").every(1000, function() end)
]])
service.register({ name = "slow", exec = { "/srv/slow.lua" }, type = "notify" })
service.start("slow")
eq(fs.existsSync("/srv/ready"), true, "start waited for ready()")
eq(service.status("slow").state, "running")
service.stop("slow")

-- enable / disable, list
service.disable("slow")
eq(service.status("slow").enabled, false)
service.enable("slow")
eq(service.status("slow").enabled, true)
local names = {}
for _, entry in ipairs(service.list()) do names[entry.name] = entry.state end
eq(names.slow, "inactive")
eq(names.beacon, "inactive")

-- Unknown, broken and invalid units.
local err = throws(function() service.status("nope") end, "ENOENT")
eq(err.message, "Unit nope not found")
throws(function() service.enable("nope") end, "ENOENT")
fs.writeFileSync("/etc/services/broken.json", '{ "exec": 3 }')
eq(message(serviceAsync.start, "broken"), "unit broken: exec must be an array of strings")
fs.rmSync("/etc/services/broken.json")
eq(message(service.register, { name = "bad name", exec = "/x" }), "unit bad name: invalid name (letters, digits, _ . @ - only)")
eq(message(service.register, { name = "bad", exec = {} }), "unit bad: exec must name a program")
eq(message(service.register, { name = "bad", exec = "/x", restart = "sometimes" }),
    "unit bad: restart must be 'no', 'on-failure' or 'always'")
eq(message(service.register, { name = "bad", exec = "/x", devices = { "oven" } }),
    "unit bad: devices: unknown kind oven (standard, turtle, pocket, command)")
eq(fs.existsSync("/etc/services/bad.json"), false, "an invalid unit is not written")
throws(function() service.register({ exec = "/x" }) end, "ERR_INVALID_ARG_TYPE")

-- unregister
for _, name in ipairs({ "beacon", "plain", "slow" }) do service.unregister(name) end
eq(fs.existsSync("/etc/services/beacon.json"), false, "unregister deletes the unit")
throws(function() service.unregister("beacon") end, "ENOENT")

eq(service.current(), nil, "a program that is no service")
