-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The twin of stdio/config.ts: typed, validated values in /etc/<name>.json, change events, and the JS `config`
-- program and JS listeners working with a Lua program's configuration.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local config = require("config")
local fs = require("fs")
local json = require("json")
local async = require("internal/async")
local child_process = require("child_process")

local function text(file)
    local found, content = pcall(fs.readFileSync, file, "utf8")
    return found and content or nil
end

local function sleep(ticks) async.sleep(ticks * 50) end

local schema = {
    timeout = { type = "number", default = 2, min = 0, max = 60, description = "Seconds to wait." },
    label = { type = "string", default = "" },
    count = { type = "number", default = 3, integer = true },
    name = { type = "string", default = "x", enum = { "x", "y" } },
    verbose = { type = "boolean", default = false },
    tags = { type = "array", items = "string", default = { "a" } },
    empty = { type = "array", default = {} },
    map = { type = "object", values = "number", default = {} },
    odd = { type = "any", default = 1, validate = function(v)
        if type(v) == "number" and v % 2 == 1 then return nil end
        return "must be odd"
    end },
}
local cfg = config.define("demo", schema)
eq(config.define("demo", schema), cfg, "the same schema again gives the same handle")
throws(function() config.define("demo", { timeout = { type = "number", default = 1 } }) end, "ERR_CONFIG_INVALID")

-- defaults, nothing on disk
eq(cfg:get("timeout"), 2)
eq(cfg:has("timeout"), false)
eq(fs.existsSync("/etc/demo.json"), false)
eq(config.get("demo.timeout"), 2)
eq(getmetatable(cfg:get("empty")), json.array_mt, "an empty table default of an array is an empty array")
eq(cfg:keys()[1], "count", "the keys come sorted")

-- set / persist / unset
cfg:set("timeout", 5)
eq(cfg:get("timeout"), 5)
eq(cfg:has("timeout"), true)
eq(json.decode(text("/etc/demo.json")).timeout, 5, "persisted")
fs.writeFileSync("/etc/demo.json", '{"timeout": 7}')
eq(cfg:get("timeout"), 7, "edits by hand count")
fs.writeFileSync("/etc/demo.json", '{"timeout": "soon"}')
eq(cfg:get("timeout"), 2, "an invalid stored value falls back to the default")
fs.writeFileSync("/etc/demo.json", "not json")
eq(cfg:get("timeout"), 2, "a broken file is ignored")
fs.rmSync("/etc/demo.json")
cfg:set("timeout", 9)
cfg:unset("timeout")
eq(cfg:get("timeout"), 2)
eq(fs.existsSync("/etc/demo.json"), false, "the file of an empty configuration goes away")

cfg:set("timeout", 4)
eq(text("/etc/demo.json"), '{\n  "timeout": 4\n}\n', "indented JSON, as JS writes it")
fs.writeFileSync("/etc/demo.json", "[1]")
throws(function() cfg:set("timeout", 3) end, "ERR_CONFIG_INVALID", "a file that is no object is not overwritten")
eq(text("/etc/demo.json"), "[1]")
fs.rmSync("/etc/demo.json")

cfg:set("empty", {})
eq(text("/etc/demo.json"), '{\n  "empty": []\n}\n', "an empty table set for an array is stored as []")
cfg:unset("empty")

-- copies, not references
local tags = cfg:get("tags")
tags[#tags + 1] = "b"
eq(#cfg:get("tags"), 1)

-- validation
throws(function() cfg:set("timeout", "x") end, "ERR_CONFIG_INVALID")
local err = throws(function() cfg:set("timeout", 61) end, "ERR_CONFIG_INVALID")
eq(err.message, "demo.timeout: must be at most 60")
eq(err.name, "ConfigError")
throws(function() cfg:set("timeout", 0 / 0) end, "ERR_CONFIG_INVALID", "finite")
eq(throws(function() cfg:set("count", 1.5) end, "ERR_CONFIG_INVALID").message, "demo.count: expected an integer")
eq(throws(function() cfg:set("name", "z") end, "ERR_CONFIG_INVALID").message, 'demo.name: must be one of "x", "y"')
throws(function() cfg:set("verbose", 1) end, "ERR_CONFIG_INVALID")
eq(throws(function() cfg:set("tags", { "a", 1 }) end, "ERR_CONFIG_INVALID").message,
    "demo.tags: items: expected a string, got number")
throws(function() cfg:set("map", { a = "b" }) end, "ERR_CONFIG_INVALID")
eq(throws(function() cfg:set("odd", 2) end, "ERR_CONFIG_INVALID").message, "demo.odd: must be odd")
throws(function() cfg:set("odd", nil) end, "ERR_CONFIG_INVALID")
throws(function() cfg:get("nope") end, "ERR_CONFIG_UNKNOWN")
throws(function() config.get("nothing.x") end, "ERR_CONFIG_UNKNOWN")
throws(function() config.define("bad", { k = { type = "number", default = "x" } }) end, "ERR_CONFIG_INVALID")
throws(function() config.define("bad name", {}) end, "ERR_CONFIG_INVALID")
throws(function() config.Config.new("x", { k = { type = "nope", default = 1 } }) end, "ERR_CONFIG_INVALID")
eq(fs.existsSync("/etc/demo.json"), false, "nothing was stored by the failures")
cfg.schema.timeout.max = 1e9
throws(function() cfg:set("timeout", 61) end, "ERR_CONFIG_INVALID", "the schema the handle checks with is its own")

-- parse
eq(config.parse("demo.timeout", "4.5"), 4.5)
eq(config.parse("demo.verbose", "yes"), true)
eq(config.parse("demo.name", "y"), "y")
eq(config.parse("demo.tags", '["q"]')[1], "q")
throws(function() config.parse("demo.timeout", "abc") end, "ERR_CONFIG_INVALID")
throws(function() config.parse("demo.tags", "[q") end, "ERR_CONFIG_INVALID")

-- list
local entry = config.list("demo.time")[1]
eq(entry.path, "demo.timeout")
eq(entry.isSet, false)
eq(entry.description, "Seconds to wait.")

-- change events: listeners run on a later turn, only for real changes
local seen = {}
cfg:on("change", function(c) seen[#seen + 1] = c.path .. ":" .. tostring(c.oldValue) .. ">" .. tostring(c.value) end)
cfg:set("timeout", 3)
cfg:set("timeout", 3)
cfg:unset("timeout")
cfg:unset("timeout")
eq(#seen, 0, "not called while the setter runs")
sleep(1)
eq(table.concat(seen, ","), "demo.timeout:2>3,demo.timeout:3>2", "own changes, only real ones")

local once = 0
local function counter() once = once + 1 end
cfg:once("change", counter)
cfg:set("count", 6)
cfg:set("count", 7)
sleep(1)
eq(once, 1, "once")
cfg:unset("count")

-- The JS `config` program sets a key of this Lua program's configuration; the change reaches the Lua listener.
local function program(...)
    local r = child_process.spawnSync("/rom/os/bin/config", { ... }, { stdio = "pipe", cwd = "/" })
    return r.status, r.stdout, r.stderr
end
local status, _, stderr = program("set", "demo.timeout", "8")
eq(status, 0, stderr)
eq(stderr, "config: demo.timeout: not defined in this boot, stored without validation\n",
    "the JS program does not know the Lua schema")
sleep(1)
eq(seen[#seen], "demo.timeout:2>8", "the change made by the JS program")
eq(cfg:get("timeout"), 8)
local _, out = program("get", "demo.timeout")
eq(out, "8\n")

-- A JS listener hears a change made in Lua.
fs.writeFileSync("/listener.js", [[
    const config = require('config'), fs = require('fs');
    config.on('change', (c) => { fs.writeFileSync('/heard.txt', c.path + '=' + JSON.stringify(c.value)); process.exit(0); });
    fs.writeFileSync('/ready.txt', 'ready');
    setInterval(() => {}, 1000);
]])
local listener = child_process.spawn("/listener.js")
for _ = 1, 100 do
    if fs.existsSync("/ready.txt") then break end
    sleep(1)
end
ok(fs.existsSync("/ready.txt"), "the JS listener started")
cfg:set("tags", { "q", "r" })
local code = async.await(1, function(callback) listener:on("close", callback) end)
eq(code, 0)
eq(text("/heard.txt"), 'demo.tags=["q","r"]', "a JS listener hears the Lua change")
cfg:unset("tags")
cfg:unset("timeout")

-- values without a schema
config.rawSet("later.x", 5)
eq(config.rawGet("later.x"), 5)
eq(config.rawKeys("later")[1], "x")
config.rawUnset("later.x")
eq(fs.existsSync("/etc/later.json"), false)
throws(function() config.rawSet("nodot", 1) end, "ERR_CONFIG_INVALID")

-- a hand-broken file is neither lost nor overwritten
fs.writeFileSync("/etc/demo.json", '{"timeout": 5,}')
eq(cfg:get("timeout"), 2, "reading falls back to the defaults")
eq(throws(function() cfg:set("timeout", 4) end, "ERR_CONFIG_INVALID").message, "/etc/demo.json: invalid JSON")
eq(text("/etc/demo.json"), '{"timeout": 5,}', "the file is untouched")
fs.rmSync("/etc/demo.json")
ok(true)
