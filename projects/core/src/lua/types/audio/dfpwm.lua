-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta audio/dfpwm

---DFPWM1a, the speaker's audio format (1 bit per sample, 48 kHz mono), in the form of CC's `cc.audio.dfpwm`: PCM is a
---table of numbers from -128 to 127, DFPWM data a string of bytes (8 samples per byte).
---@class DfpwmModule
---@field SAMPLE_RATE integer Samples per second of DFPWM audio (48000, what the speaker plays).
local dfpwm = {}

---An encoder for one stream: a function that takes PCM and gives DFPWM bytes. It keeps the stream's state, so use
---one encoder per stream. A last group of fewer than 8 samples is padded with silence.
---@return fun(pcm: number[]): string
function dfpwm.make_encoder() end

---A decoder for one stream: a function that takes DFPWM bytes and gives PCM, 8 samples per byte. It keeps the
---stream's state, so use one decoder per stream.
---@return fun(data: string): number[]
function dfpwm.make_decoder() end

---Encode a whole sound.
---@param pcm number[]
---@return string
function dfpwm.encode(pcm) end

---Decode a whole sound.
---@param data string
---@return number[]
function dfpwm.decode(data) end

return dfpwm
