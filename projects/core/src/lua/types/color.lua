-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta color

---RGBA colours, what a palette entry of a TTY shows (after LÖVE's colours with CC's names): a colour is a table of its
---channels whose methods give new colours; `==`, `+` and `tostring` work on it.
---@class ColorModule
---@field dye DyeIds The 16 Minecraft dyes by id, read-only.
local color = {}

---Anything with integer `r`, `g` and `b` channels (0–255), and optionally alpha `a` (0–1, default 1).
---@class RgbaChannels
---@field r integer
---@field g integer
---@field b integer
---@field a? number

---An RGBA colour: r, g, b 0–255, alpha 0–1.
---@class Color
---@field r integer
---@field g integer
---@field b integer
---@field a number Alpha: 0 transparent … 1 opaque.
---@operator add(Color): Color
local Color = {}

---Whether `other` has the same channels (alpha included); `a == b` says the same.
---@param other Color
---@return boolean
function Color:equals(other) end

---The colours added (additive mixing, like light), each in proportion to its alpha: the result's alpha is the sum (at
---most 1), its channels the alpha-weighted sum divided by that (at most 255). `a + b` is the same.
---@param other Color
---@return Color
function Color:add(other) end

---Brighter: each of r, g, b moved `amount` (0–1) of the way to 255 (1 is white); alpha stays.
---@param amount number
---@return Color
function Color:lighten(amount) end

---Darker: each of r, g, b moved `amount` (0–1) of the way to 0 (1 is black); alpha stays.
---@param amount number
---@return Color
function Color:darken(amount) end

---The same colour with alpha `a` (0 transparent … 1 opaque).
---@param a number
---@return Color
function Color:withAlpha(a) end

---`0xRRGGBB` (without alpha).
---@return integer
function Color:toNumber() end

---`"#rrggbb"`, or `"#rrggbbaa"` if not opaque; `tostring(c)` is the same.
---@return string
function Color:toHex() end

---A colour from its channels: `r`, `g`, `b` integers 0–255, alpha `a` 0–1 (default 1, opaque).
---@param r integer
---@param g integer
---@param b integer
---@param a? number
---@return Color
function color.new(r, g, b, a) end

---A colour from `"#rrggbb"` / `"#rrggbbaa"` / `"#rgb"` / `"#rgba"`, a `0xRRGGBB` number (opaque), a table with `r`,
---`g`, `b` (and `a`) or `{ r, g, b, a? }` (a colour as it is). Text that is no colour gives nil and an error.
---@param value Color|string|integer|RgbaChannels|number[]
---@return Color|nil
---@return table|nil err
function color.from(value) end

---Whether `value` is a colour (made by `color.new` or `color.from`).
---@param value any
---@return boolean
function color.isColor(value) end

---The 16 Minecraft dyes by id (Minecraft's ids, not CC's bit masks): the channels of a bundled cable
---(`redstone.setBundledOutput`), wool colours, ….
---@class DyeIds
---@field white 0
---@field orange 1
---@field magenta 2
---@field lightBlue 3
---@field yellow 4
---@field lime 5
---@field pink 6
---@field gray 7
---@field grey 7
---@field lightGray 8
---@field lightGrey 8
---@field cyan 9
---@field purple 10
---@field blue 11
---@field brown 12
---@field green 13
---@field red 14
---@field black 15

return color
