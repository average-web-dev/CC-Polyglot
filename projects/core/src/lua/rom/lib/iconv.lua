-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `iconv`: converting text between encodings (20.L L6, after lua-iconv: `iconv.new(to, from)`, `cd:iconv(s)`), Lua's
--- form of JS's TextDecoder / TextEncoder. A Lua string is bytes and Lua's text is UTF-8, so what is left is UTF-8
--- from and to ISO-8859-1 and windows-1252, and checking or repairing UTF-8 that arrives in chunks. The decoders are
--- Java's (internal/codec).

local codec = require("internal/codec")
local errors = require("internal/errors")
local validators = require("internal/validators")

local iconv = {}

--- The encodings by their lower-case names and aliases (as iconv names them).
local ENCODINGS = {
    ["utf-8"] = "utf-8", utf8 = "utf-8",
    ["iso-8859-1"] = "latin1", ["iso8859-1"] = "latin1", latin1 = "latin1", l1 = "latin1",
    ["windows-1252"] = "windows-1252", cp1252 = "windows-1252",
}

local Converter = {}
Converter.__index = Converter

local function notSupported(to, from)
    return errors.new("RangeError", "ERR_ENCODING_NOT_SUPPORTED",
        'The conversion from "' .. from .. '" to "' .. to .. '" is not supported', 3)
end

--- A converter from `from` to `to` (one of them UTF-8, or both), or nil and an error (`ERR_ENCODING_NOT_SUPPORTED`).
--- Options: `fatal` (invalid UTF-8 gives nil and an error instead of U+FFFD), `bom = "keep"` (a leading UTF-8 byte
--- order mark stays).
function iconv.new(to, from, options)
    validators.validateString(to, "to")
    validators.validateString(from, "from")
    if options ~= nil then validators.validateTable(options, "options") end
    local target, source = ENCODINGS[string.lower(to)], ENCODINGS[string.lower(from)]
    if target == nil or source == nil or (target ~= "utf-8" and source ~= "utf-8") then
        return nil, notSupported(to, from)
    end
    local fatal = options ~= nil and options.fatal == true
    local self = setmetatable({ to = target, from = source, fatal = fatal }, Converter)
    if source == "utf-8" then
        self.decoder = codec.createUtf8Decoder({ fatal = fatal, ignoreBOM = options ~= nil and options.bom == "keep" })
    end
    return self
end

--- UTF-8 (valid: it comes from the decoder) → ISO-8859-1, `?` for what it cannot represent, as windows-1252 does.
local function latin1(text)
    local out = {}
    for _, c in utf8.codes(text) do out[#out + 1] = c < 256 and string.char(c) or "?" end
    return table.concat(out)
end

--- UTF-8 → the target encoding.
local function encode(self, text)
    if self.to == "latin1" then return latin1(text) end
    if self.to == "windows-1252" then return codec.windows1252Encode(text) end
    return text
end

local function run(self, bytes, more)
    if self.from == "latin1" then return codec.latin1Decode(bytes) end
    if self.from == "windows-1252" then return codec.windows1252Decode(bytes) end
    local ok, text = pcall(self.decoder.decode, self.decoder, bytes, more)
    if not ok then return nil, text end
    return encode(self, text)
end

--- Convert the next chunk. A UTF-8 sequence cut at the end of a chunk is completed by the next one; `finish` ends the
--- stream. Gives the converted text, or nil and an error (`ERR_ENCODING_INVALID_ENCODED_DATA`) for invalid UTF-8 when
--- the converter is fatal.
function Converter:iconv(bytes)
    validators.validateString(bytes, "bytes")
    return run(self, bytes, true)
end

--- End the stream: what an incomplete UTF-8 sequence at its end gives (U+FFFD, or nil and an error when fatal). The
--- converter starts a new stream afterwards.
function Converter:finish()
    if self.decoder == nil then return "" end
    return run(self, "", false)
end

--- Convert a whole string at once: `iconv.new(to, from, options)` and one chunk.
function iconv.convert(text, to, from, options)
    local cd, err = iconv.new(to, from, options)
    if cd == nil then return nil, err end
    local head, problem = cd:iconv(text)
    if head == nil then return nil, problem end
    local tail, last = cd:finish()
    if tail == nil then return nil, last end
    return head .. tail
end

return iconv
