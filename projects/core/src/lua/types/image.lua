-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta image

---Pixels, lines, boxes and images on a Term (after CC's `paintutils` and `nft`): positions from 1, colours the TTY's
---indices 0–15, the Term first. Drawing keeps the Term's cursor and colours; cells outside the Term are skipped.
---@class ImageModule
local image = {}

---A row of a text image (`parseNft`): text with one text and one background blit digit per character.
---@class NftRow
---@field text string
---@field foreground string Blit digits, one per character: the text colours.
---@field background string Blit digits, one per character: the background colours.

---The blit digit of a colour index (`0` white … `f` black).
---@param color integer
---@return string
function image.blitDigit(color) end

---Read .nfp text (`paintutils.parseImage`): a row per line, a colour index per pixel; a pixel that is no blit digit is
---transparent (`false`).
---@param text string
---@return (integer|false)[][]
function image.parseImage(text) end

---Read an .nfp file; nil and the error when it cannot be read.
---@param path string
---@return (integer|false)[][]|nil image
---@return table? err
function image.loadImage(path) end

---Read .nft text (`nft.parse`): `\31<digit>` sets the text colour, `\30<digit>` the background; each line starts
---white on black.
---@param text string
---@return NftRow[]
function image.parseNft(text) end

---Read an .nft file; nil and the error when it cannot be read.
---@param path string
---@return NftRow[]|nil image
---@return table? err
function image.loadNft(path) end

---Colour one cell.
---@param term term.Term
---@param x number
---@param y number
---@param color integer
function image.drawPixel(term, x, y, color) end

---A straight line from (x1, y1) to (x2, y2), both included.
---@param term term.Term
---@param x1 number
---@param y1 number
---@param x2 number
---@param y2 number
---@param color integer
function image.drawLine(term, x1, y1, x2, y2, color) end

---The outline of the box with the corners (x1, y1) and (x2, y2).
---@param term term.Term
---@param x1 number
---@param y1 number
---@param x2 number
---@param y2 number
---@param color integer
function image.drawBox(term, x1, y1, x2, y2, color) end

---The box with the corners (x1, y1) and (x2, y2), filled.
---@param term term.Term
---@param x1 number
---@param y1 number
---@param x2 number
---@param y2 number
---@param color integer
function image.drawFilledBox(term, x1, y1, x2, y2, color) end

---A pixel image (`parseImage`) or a text image (`parseNft`) with its top left corner at (x, y); transparent pixels
---(false or nil) keep what is there.
---@param term term.Term
---@param img (integer|false)[][]|NftRow[]
---@param x number
---@param y number
function image.drawImage(term, img, x, y) end

return image
