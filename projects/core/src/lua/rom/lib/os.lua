-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `os`: Node's operating system information (os.ts in Lua). Not the global `os` of Lua's standard library
--- (`os.time`, `os.date`, …), which stays as it is: `require("os")` is this module.

local system = require("system")
local env = require("env")

local M = { EOL = "\n" }

--- The operating system's constants: the signals by name (`constants.signals.SIGTERM` is 15).
M.constants = { signals = system.Signal }

--- The computer's hostname: /etc/hostname, else its label, else `computer-<id>`.
M.hostname = require("internal/hostname").hostname

--- Seconds since the computer started.
function M.uptime() return system.clock() end

--- The platform, as `process.platform` reports it.
function M.platform() return "computercraft" end

--- The operating system's name (as `uname -s`).
function M.type() return "CC: Polyglot" end

--- The operating system's release: the mod version ("" if the host does not say).
function M.release() return string.match(system.getHost(), "^CC: Polyglot (%S+)") or "" end

--- The full version string of the host (mod and Minecraft version).
function M.version() return system.getHost() end

--- The CPU architecture: the engine computers run Lua on.
function M.arch() return "cobalt" end

--- The home directory: `HOME` if set, otherwise `/`.
function M.homedir() return env.get("HOME") or "/" end

--- The directory for temporary files: `TMPDIR` if set, otherwise `/tmp`.
function M.tmpdir() return env.get("TMPDIR") or "/tmp" end

return M
