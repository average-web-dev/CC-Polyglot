-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `color`: RGBA colours (20.L L6f), what a palette entry of a TTY shows (`term:getPaletteColor` /
--- `setPaletteColor`). Lua's form of JS's `Color` after LÖVE's colours with CC's names: a colour is a table of its
--- channels (`r`, `g`, `b` integers 0–255, alpha `a` 0–1, 1 = opaque) whose methods give new colours; `==`, `+` and
--- `tostring` work on it. The dyes are CC-style lower-case constants: `color.dye.white` (0) … `color.dye.black` (15),
--- Minecraft's ids, not CC's bit masks.
---
--- ```lua
--- local sky = assert(color.from("#87ceeb"))
--- print(sky.r, tostring(sky))               --> 135  #87ceeb
--- local dusk = sky:darken(0.5) + color.new(0, 0, 20)
--- ```

local errors = require("internal/errors")
local validators = require("internal/validators")

local color = {}

local Color = {}
Color.__index = Color
Color.__name = "Color"

local function checkChannel(value, name)
    validators.validateInteger(value, name, 0, 255)
end

local function checkUnit(value, name)
    validators.validateNumber(value, name)
    if not (value >= 0 and value <= 1) then errors.raise(errors.outOfRange(name, ">= 0 && <= 1", value, 3)) end
end

local function make(r, g, b, a)
    return setmetatable({ r = r, g = g, b = b, a = a }, Color)
end

local function colorArg(value, name)
    if getmetatable(value) ~= Color then errors.raise(errors.invalidArgType(name, "Color", value, 3)) end
    return value
end

--- A colour from its channels: `r`, `g`, `b` integers 0–255, alpha `a` 0–1 (default 1, opaque).
function color.new(r, g, b, a)
    checkChannel(r, "r")
    checkChannel(g, "g")
    checkChannel(b, "b")
    if a == nil then a = 1 else checkUnit(a, "a") end
    return make(r, g, b, a)
end

local HEX_FORMS = "must be '#rrggbb', '#rrggbbaa', '#rgb' or '#rgba'"

--- A colour from `"#rrggbb"` / `"#rrggbbaa"` / `"#rgb"` / `"#rgba"`, a `0xRRGGBB` number (opaque), a table with `r`,
--- `g`, `b` (and `a`) or `{ r, g, b, a? }` (a colour as it is). Text that is no colour gives nil and an error.
function color.from(value)
    if getmetatable(value) == Color then return value end
    local kind = type(value)
    if kind == "string" then
        local digits = value:match("^#(%x+)$")
        if digits == nil or (#digits ~= 3 and #digits ~= 4 and #digits ~= 6 and #digits ~= 8) then
            return nil, errors.invalidArgValue("value", value, HEX_FORMS, 2)
        end
        if #digits <= 4 then digits = digits:gsub(".", "%0%0") end
        local function channel(i) return tonumber(digits:sub(i * 2 + 1, i * 2 + 2), 16) end
        return make(channel(0), channel(1), channel(2), #digits == 8 and channel(3) / 255 or 1)
    elseif kind == "number" then
        validators.validateInteger(value, "value", 0, 0xffffff)
        return make(math.floor(value / 65536) % 256, math.floor(value / 256) % 256, value % 256, 1)
    elseif kind == "table" then
        if value.r ~= nil then return color.new(value.r, value.g, value.b, value.a) end
        if #value == 3 or #value == 4 then return color.new(value[1], value[2], value[3], value[4]) end
    end
    errors.raise(errors.invalidArgType("value", { "Color", "string", "number", "table with r, g and b" }, value, 2))
end

--- Whether `other` has the same channels (alpha included); `a == b` says the same for two colours.
function Color:equals(other)
    local o = colorArg(other, "other")
    return self.r == o.r and self.g == o.g and self.b == o.b and self.a == o.a
end

local function round(n) return math.floor(n + 0.5) end

--- The colours added (additive mixing, like light), each in proportion to its alpha: the result's alpha is the sum
--- (at most 1), its channels the alpha-weighted sum divided by that (at most 255). `a + b` is the same.
function Color:add(other)
    local o = colorArg(other, "other")
    local alpha = math.min(self.a + o.a, 1)
    if alpha == 0 then return make(0, 0, 0, 0) end
    local function mix(x, y) return math.min(round((x * self.a + y * o.a) / alpha), 255) end
    return make(mix(self.r, o.r), mix(self.g, o.g), mix(self.b, o.b), alpha)
end

--- Brighter: each of r, g, b moved `amount` (0–1) of the way to 255 (1 is white); alpha stays.
function Color:lighten(amount)
    checkUnit(amount, "amount")
    local function up(c) return round(c + (255 - c) * amount) end
    return make(up(self.r), up(self.g), up(self.b), self.a)
end

--- Darker: each of r, g, b moved `amount` (0–1) of the way to 0 (1 is black); alpha stays.
function Color:darken(amount)
    checkUnit(amount, "amount")
    local function down(c) return round(c * (1 - amount)) end
    return make(down(self.r), down(self.g), down(self.b), self.a)
end

--- The same colour with alpha `a` (0 transparent … 1 opaque).
function Color:withAlpha(a)
    checkUnit(a, "a")
    return make(self.r, self.g, self.b, a)
end

--- `0xRRGGBB` (without alpha).
function Color:toNumber()
    return self.r * 65536 + self.g * 256 + self.b
end

--- `"#rrggbb"`, or `"#rrggbbaa"` if not opaque; `tostring(c)` is the same.
function Color:toHex()
    local text = string.format("#%02x%02x%02x", self.r, self.g, self.b)
    if self.a ~= 1 then text = text .. string.format("%02x", round(self.a * 255)) end
    return text
end

Color.__tostring = Color.toHex
Color.__add = Color.add
Color.__eq = Color.equals

--- Whether `value` is a colour (made by `color.new` or `color.from`).
function color.isColor(value)
    return getmetatable(value) == Color
end

--- The 16 Minecraft dyes by id: the channels of a bundled cable (`redstone.setBundledOutput`), wool colours, ….
local DYES = {
    white = 0, orange = 1, magenta = 2, lightBlue = 3, yellow = 4, lime = 5, pink = 6, gray = 7, grey = 7,
    lightGray = 8, lightGrey = 8, cyan = 9, purple = 10, blue = 11, brown = 12, green = 13, red = 14, black = 15,
}
-- A read-only view: the ids live in DYES, so an assignment to an existing name reaches __newindex too.
color.dye = setmetatable({}, {
    __index = function(_, name)
        local id = DYES[name]
        if id == nil then error("color.dye has no dye '" .. tostring(name) .. "'", 2) end
        return id
    end,
    __newindex = function() error("color.dye is read-only", 2) end,
    __pairs = function() return next, DYES, nil end,
})

return color
