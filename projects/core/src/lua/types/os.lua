-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta os

---Node's operating system information: `require("os")`. The global `os` stays Lua's standard library.
---@class OsModule
---@field EOL "\n" The end-of-line marker.
---@field constants { signals: table<string, integer> } The signals by name (`constants.signals.SIGTERM` is 15).
local os = {}

---The computer's hostname: /etc/hostname, else its label, else `computer-<id>`.
---@return string
function os.hostname() end

---Seconds since the computer started.
---@return number
function os.uptime() end

---The platform, as `process.platform` reports it.
---@return "computercraft"
function os.platform() end

---The operating system's name (as `uname -s`).
---@return string
function os.type() end

---The operating system's release: the mod version ("" if the host does not say).
---@return string
function os.release() end

---The full version string of the host (mod and Minecraft version).
---@return string
function os.version() end

---The CPU architecture: the engine computers run Lua on (`cobalt`).
---@return string
function os.arch() end

---The home directory: `HOME` if set, otherwise `/`.
---@return string
function os.homedir() end

---The directory for temporary files: `TMPDIR` if set, otherwise `/tmp`.
---@return string
function os.tmpdir() end

return os
