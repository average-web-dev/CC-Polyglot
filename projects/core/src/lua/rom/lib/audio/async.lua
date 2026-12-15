-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `audio/async` (20.L L6i): `audio` in a task (JS's `audio/promises`): the speaker calls and a source's download
--- wait in the task, so the process's other tasks go on.

local player = require("internal/audio_player")
local peripheral = require("peripheral/async")
local http = require("http/async")

return player.flavour(peripheral.call, function(url) return http.request(url) end)
