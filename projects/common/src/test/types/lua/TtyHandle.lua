---@meta

---A TTY as seen by scripts: its three pipes, its mode and its size.
---@class TtyHandle
local TtyHandle = {}

---The id of this TTY.
---@return number
function TtyHandle:getId() end

---What programs read; writing to it is like typing.
---@return PipeHandle
function TtyHandle:getStdin() end

---What programs write.
---@return PipeHandle
function TtyHandle:getStdout() end

---What programs write as errors.
---@return PipeHandle
function TtyHandle:getStderr() end

---Whether the TTY is in raw mode (input is passed through as typed) rather than cooked mode (line editing and echo).
---@return boolean
function TtyHandle:isRaw() end

---Switch raw mode on or off.
---@param raw boolean
function TtyHandle:setRaw(raw) end

---The size of the TTY.
---@return TtySize
function TtyHandle:getSize() end

---Whether the device showing this TTY shows colours (virtual TTYs do).
---@return boolean
function TtyHandle:isColor() end

---The cursor column of the device showing this TTY.
---@return number|nil
function TtyHandle:getCursorColumn() end

---The escape sequences that switch on the modes programs asked the device showing this TTY for and that are on now (alternate screen, mouse reports, bracketed paste): job control saves them when a program is stopped and writes them again when it continues.
---@return string|nil
function TtyHandle:getModes() end

---Whether the device showing this TTY reports the mouse in pixels (SGR-Pixels, ESC [ ? 1016 h): the coordinates of its mouse reports are then pixels of its framebuffer grid (6 × 9 per cell), not cells.
---@return boolean
function TtyHandle:isMousePixels() end

---The colour the device showing this TTY uses for a colour index (what ESC ] 4 set, else the default).
---@param index number
---@return number|nil
function TtyHandle:getPaletteColor(index) end

---Change the size of a virtual TTY.
---@param columns number
---@param rows number
function TtyHandle:setSize(columns, rows) end

---Whether the size can be changed with setSize.
---@return boolean
function TtyHandle:isResizable() end

---Whether the device showing this TTY has a display a program can draw on directly (openFramebuffer): screen consoles and monitors do, virtual TTYs do not.
---@return boolean
function TtyHandle:hasFramebuffer() end

---Take the display of the device showing this TTY for direct drawing (#91), until the framebuffer is closed or the calling process ends.
---@return FramebufferHandle
function TtyHandle:openFramebuffer() end
