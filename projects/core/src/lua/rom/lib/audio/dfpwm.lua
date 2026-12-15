-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `audio/dfpwm` (20.L L6i): DFPWM1a, the speaker's audio format (1 bit per sample, 48 kHz mono), in the form of CC's
--- `cc.audio.dfpwm` taken whole: `make_encoder()` / `make_decoder()` give functions that keep the state of one stream,
--- `encode` / `decode` take a whole sound. PCM is a table of numbers from -128 to 127, DFPWM data a string of bytes (8
--- samples per byte). The codec is the native `internal/codec`'s, bit-compatible with the speaker.
---
--- ```lua
--- local decoder = dfpwm.make_decoder()
--- local samples = decoder(chunk)                   -- a table of 8 numbers per byte of `chunk`
--- ```

local codec = require("internal/codec")
local errors = require("internal/errors")
local validators = require("internal/validators")

local dfpwm = {}

--- Samples per second of DFPWM audio (what the speaker plays).
dfpwm.SAMPLE_RATE = 48000

--- string.char and string.byte take and give their bytes as arguments: in pieces of at most this many.
local CHUNK = 4096
local char, floor, unpack = string.char, math.floor, table.unpack

--- PCM as bytes: each sample (-128 to 127) as a two's complement byte.
local function toBytes(pcm)
    validators.validateTable(pcm, "pcm")
    local parts, bytes = {}, {}
    local n = #pcm
    for start = 1, n, CHUNK do
        local last = math.min(n, start + CHUNK - 1)
        for i = start, last do
            local sample = pcm[i]
            if type(sample) ~= "number" then
                errors.raise(errors.invalidArgType("pcm[" .. i .. "]", "number", sample, 4))
            end
            sample = floor(sample)
            if sample < -128 or sample > 127 then
                errors.raise(errors.outOfRange("pcm[" .. i .. "]", ">= -128 and <= 127", sample, 4))
            end
            bytes[i - start + 1] = sample % 256
        end
        parts[#parts + 1] = char(unpack(bytes, 1, last - start + 1))
    end
    return table.concat(parts)
end

--- Bytes as PCM: each byte a signed sample.
local function toSamples(bytes)
    local pcm, n = {}, 0
    for start = 1, #bytes, CHUNK do
        for _, b in ipairs({ bytes:byte(start, math.min(#bytes, start + CHUNK - 1)) }) do
            n = n + 1
            pcm[n] = b >= 128 and b - 256 or b
        end
    end
    return pcm
end

--- An encoder for one stream: a function that takes PCM (a table of numbers from -128 to 127) and gives DFPWM bytes.
--- A last group of fewer than 8 samples is padded with silence, so feed multiples of 8 except at the stream's end.
function dfpwm.make_encoder()
    local native = codec.createDfpwmEncoder()
    return function(pcm) return native:encode(toBytes(pcm)) end
end

--- A decoder for one stream: a function that takes DFPWM bytes (a string) and gives PCM, 8 samples per byte.
function dfpwm.make_decoder()
    local native = codec.createDfpwmDecoder()
    return function(data)
        validators.validateString(data, "data")
        return toSamples(native:decode(data))
    end
end

--- Encode a whole sound (a last group of fewer than 8 samples is padded with silence).
function dfpwm.encode(pcm) return dfpwm.make_encoder()(pcm) end

--- Decode a whole sound.
function dfpwm.decode(data) return dfpwm.make_decoder()(data) end

return dfpwm
