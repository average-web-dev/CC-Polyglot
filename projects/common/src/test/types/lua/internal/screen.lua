---@meta internal/screen

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---The screen of the computer, as a set of virtual consoles: each one is a TTY whose output is shown on the screen while it is the visible one.
---@class ScreenAPI
local screen = {}

---Take over the screen: from now on it shows the visible console, and keyboard and mouse input go to it.
function screen.activate() end

---Whether the screen shows the consoles yet.
---@return boolean
function screen.isActive() end

---The TTYs of the virtual consoles, in order.
---@return TtyHandle[]
function screen.getConsoles() end

---The TTY of a virtual console.
---@param index number Counts from 1.
---@return TtyHandle
function screen.getConsole(index) end

---The number of virtual consoles.
---@return number
function screen.getConsoleCount() end

---The console that is shown.
---@return number # Counts from 1.
function screen.getVisible() end

---Show another console.
---@param index number Counts from 1.
function screen.show(index) end

---Whether the screen can show colours (an advanced computer).
---@return boolean
function screen.isColor() end

return screen
