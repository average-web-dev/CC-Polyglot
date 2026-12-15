-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `audio` (20.L L6i): the computer's speakers, Lua's form of JS's `audio` and `Audio` after LÖVE's `love.audio` and
--- CC's speaker: `playNote(instrument, volume, pitch, speakers?)`, `playSound(name, volume, pitch, speakers?)` and
--- `stop(speakers?)` go to every speaker (or the ones named) in the same tick; `newSource(src, options)` gives a source
--- that streams a sound (DFPWM or mono 48 kHz PCM WAV) in the background with `play`, `pause`, `stop`, `seek`, `tell`,
--- and "play", "pause", "ended" and "error" events. A URL is fetched blocking; `audio/async` waits in its task.
---
--- ```lua
--- local music = assert(audio.newSource("/music/song.dfpwm", { volume = 0.5 }))
--- music:on("ended", function() print("done") end)
--- assert(music:play())
--- ```

local player = require("internal/audio_player")
local peripheral = require("peripheral")
local http = require("http")

return player.flavour(peripheral.call, function(url) return http.request(url) end)
