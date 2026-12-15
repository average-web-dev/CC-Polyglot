-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta audio/async

---`audio` in a task: the speaker calls and a source's download wait in the calling task, so the process's other
---tasks go on.
---@class AudioAsyncModule
local audio = {}

---`audio.speakers`.
---@param speakers? string|string[]
---@return string[]|nil
---@return table|nil err
function audio.speakers(speakers) end

---`audio.playNote`, waiting in the calling task.
---@param instrument string
---@param volume? number
---@param pitch? number
---@param speakers? string|string[]
---@return boolean|nil
---@return table|nil err
function audio.playNote(instrument, volume, pitch, speakers) end

---`audio.playSound`, waiting in the calling task.
---@param name string
---@param volume? number
---@param pitch? number
---@param speakers? string|string[]
---@return boolean|nil
---@return table|nil err
function audio.playSound(name, volume, pitch, speakers) end

---`audio.stop`, waiting in the calling task.
---@param speakers? string|string[]
---@return true|nil
---@return table|nil err
function audio.stop(speakers) end

---`audio.newSource`; a URL is downloaded in the calling task.
---@param src string|{ data: string }
---@param options? AudioSourceOptions
---@return AudioSource|nil
---@return table|nil err
function audio.newSource(src, options) end

return audio
