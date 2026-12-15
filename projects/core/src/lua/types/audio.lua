-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta audio

---The computer's speakers (after LÖVE's `love.audio` and CC's speaker): notes, sounds and stops go to every speaker
---(or the ones named) in the same tick; `newSource` streams a sound in the background. Speakers are named by id,
---/dev path or side. The speaker calls and a URL's download block the program; `audio/async` waits in the task.
---@class AudioModule
local audio = {}

---What a source plays and how.
---@class AudioSourceOptions
---@field speakers? string|string[] The speakers (ids, /dev paths or sides); default: every speaker.
---@field volume? number 0 to 1 (1 is normal).
---@field looping? boolean Start over at the end instead of ending.

---A sound streamed to speakers: DFPWM or mono 48 kHz PCM WAV, read chunk by chunk and given to every speaker of the
---play when it has room, so they stay in sync. A playing source keeps the program alive until it ends; when the
---program ends first, the speakers are stopped. Events: "play" (the first chunk is with the speakers), "pause",
---"ended" and "error" (with the error; all speakers were detached).
---@class AudioSource: events.EventEmitter
local AudioSource = {}

---Start or continue playing (in the background): true, or nil and an `ERR_NO_SPEAKER` error. At the end it starts
---over.
---@return true|nil
---@return table|nil err
function AudioSource:play() end

---Stop playing; the position stays.
function AudioSource:pause() end

---Stop playing and go back to the start.
function AudioSource:stop() end

---Whether the source plays (`play()` was called and it has not paused, stopped or ended since).
---@return boolean
function AudioSource:isPlaying() end

---Continue from `seconds` (clamped to the sound); a playing source goes on from there.
---@param seconds number
function AudioSource:seek(seconds) end

---Where the playback is, in seconds.
---@return number
function AudioSource:tell() end

---The length in seconds.
---@return number
function AudioSource:getDuration() end

---The volume, 0 to 1.
---@return number
function AudioSource:getVolume() end

---Set the volume, 0 to 1 (1 is normal); it applies from the next chunk, a second or two later.
---@param volume number
function AudioSource:setVolume(volume) end

---Whether the source starts over at the end.
---@return boolean
function AudioSource:isLooping() end

---Start over at the end instead of ending.
---@param looping boolean
function AudioSource:setLooping(looping) end

---The speakers that play (ids, /dev paths or sides); empty: every speaker.
---@return string[]
function AudioSource:getSpeakers() end

---Which speakers play from the next `play()` on; nil: every speaker.
---@param speakers? string|string[]
function AudioSource:setSpeakers(speakers) end

---The ids of the speakers `speakers` names (an id, a /dev path, a side or a list; default: every speaker), or nil and
---an `ERR_NO_SPEAKER` error.
---@param speakers? string|string[]
---@return string[]|nil
---@return table|nil err
function audio.speakers(speakers) end

---Play a note of a note block instrument on every speaker (or the ones `speakers` names) in the same tick: whether
---every speaker played it, or nil and an `ERR_NO_SPEAKER` error.
---@param instrument string The instrument (`"harp"`, `"bass"`, `"bell"`, …).
---@param volume? number 0 to 3; default 1.
---@param pitch? number Semitones, 0 to 24; default 12.
---@param speakers? string|string[]
---@return boolean|nil
---@return table|nil err
function audio.playNote(instrument, volume, pitch, speakers) end

---Play a Minecraft sound on every speaker (or the ones `speakers` names): whether every speaker played it (a speaker
---plays one sound at a time), or nil and an `ERR_NO_SPEAKER` error.
---@param name string The sound's id (`"block.note_block.pling"`).
---@param volume? number 0 to 3; default 1.
---@param pitch? number 0.5 to 2; default 1.
---@param speakers? string|string[]
---@return boolean|nil
---@return table|nil err
function audio.playSound(name, volume, pitch, speakers) end

---Stop everything the speakers play (a playing source then goes silent): true, or nil and an error.
---@param speakers? string|string[]
---@return true|nil
---@return table|nil err
function audio.stop(speakers) end

---A source over a sound: `src` a path, an http(s) URL or `{ data = bytes }` (DFPWM or mono 48 kHz PCM WAV); nil and
---the error when it cannot be read or is no supported format (`ERR_AUDIO_FORMAT`, with what to convert to).
---@param src string|{ data: string }
---@param options? AudioSourceOptions
---@return AudioSource|nil
---@return table|nil err
function audio.newSource(src, options) end

return audio
