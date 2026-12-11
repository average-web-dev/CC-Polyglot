---@meta

---Direct access to the display of a TTY (#91): while it is open, the display shows these pixels instead of the TTY, like a Linux virtual console in graphics mode.
---@class FramebufferHandle
local FramebufferHandle = {}

---The size of the framebuffer.
---@return FramebufferSize
function FramebufferHandle:getSize() end

---Whether the display shows colours (otherwise every colour shows as grey).
---@return boolean
function FramebufferHandle:isColor() end

---Whether the framebuffer is still open.
---@return boolean
function FramebufferHandle:isOpen() end

---Copy a rectangle of pixels onto the display, clipped to it.
---@param x number Counts from 1.
---@param y number Counts from 1.
---@param width number
---@param height number
---@param pixels string
---@param stride? number
function FramebufferHandle:setPixels(x, y, width, height, pixels, stride) end

---Read a rectangle of pixels; pixels outside the display read as 0.
---@param x number Counts from 1.
---@param y number Counts from 1.
---@param width number
---@param height number
---@return string
function FramebufferHandle:getPixels(x, y, width, height) end

---Fill a rectangle of pixels with one colour, clipped to the display.
---@param x number Counts from 1.
---@param y number Counts from 1.
---@param width number
---@param height number
---@param color number
function FramebufferHandle:fill(x, y, width, height, color) end

---Fill the whole framebuffer with one colour.
---@param color? number
function FramebufferHandle:clear(color) end

---The display's font, to draw text into pixels: 9 bytes per character (0–255), one per row from the top, bit 1 << x set where column x (0–5, from the left) is drawn.
---@return string
function FramebufferHandle:getFont() end

---The colour a colour index shows on the display while the framebuffer is open (the TTY's palette when it was opened, until changed).
---@param index number
---@return number
function FramebufferHandle:getPaletteColor(index) end

---Change the colour a colour index shows while the framebuffer is open; the TTY's palette is not changed.
---@param index number
---@param color number
function FramebufferHandle:setPaletteColor(index, color) end

---Give every colour index its default colour.
function FramebufferHandle:resetPalette() end

---Give the display back to the TTY, which shows what was written to it meanwhile.
function FramebufferHandle:close() end
