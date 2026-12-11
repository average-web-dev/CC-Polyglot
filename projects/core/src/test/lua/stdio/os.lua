-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- os in Lua (20.L, L2): require("os") is Node's module, the global os stays Lua's. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok = prelude.eq, prelude.ok
local nodeOs = require("os")
local env = require("env")
local fs = require("fs")

ok(nodeOs ~= os, "the module is not the global")
eq(type(os.time()), "number", "the global os is Lua's")
eq(nodeOs.EOL, "\n")
eq(nodeOs.constants.signals.SIGTERM, 15)
eq(nodeOs.platform(), "computercraft")
eq(nodeOs.type(), "CC: Polyglot")
eq(nodeOs.arch(), "cobalt")
eq(nodeOs.version(), require("system").getHost())
eq(type(nodeOs.release()), "string")
eq(type(nodeOs.uptime()), "number")

eq(nodeOs.homedir(), "/")
env.set("HOME", "/home/u")
eq(nodeOs.homedir(), "/home/u")
eq(nodeOs.tmpdir(), "/tmp")

eq(nodeOs.hostname(), "computer-0")
fs.mkdirSync("/etc", { recursive = true })
fs.writeFileSync("/etc/hostname", "# comment\n  base  \n")
eq(nodeOs.hostname(), "base")
fs.writeFileSync("/etc/hostname", "localhost\n")
eq(nodeOs.hostname(), "computer-0", "a reserved name is not taken")
fs.unlinkSync("/etc/hostname")
