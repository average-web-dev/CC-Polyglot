-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta redstone

---Get and set redstone signals adjacent to this computer.
---@class RedstoneModule
local redstone = {}

---Returns a list containing the six sides of the computer.
---@return ComputerSide[]
function redstone.getSides() end

---Turn the redstone signal of a specific side on or off.
---@param side ComputerSide
---@param on boolean
function redstone.setOutput(side, on) end

---Get the current redstone output of a specific side.
---@param side ComputerSide
---@return boolean
function redstone.getOutput(side) end

---Get the current redstone input of a specific side.
---@param side ComputerSide
---@return boolean
function redstone.getInput(side) end

---Set the redstone signal strength for a specific side.
---@param side ComputerSide
---@param value number
function redstone.setAnalogOutput(side, value) end

---Set the redstone signal strength for a specific side.
---@param side ComputerSide
---@param value number
function redstone.setAnalogueOutput(side, value) end

---Get the redstone output signal strength for a specific side.
---@param side ComputerSide
---@return number
function redstone.getAnalogOutput(side) end

---Get the redstone output signal strength for a specific side.
---@param side ComputerSide
---@return number
function redstone.getAnalogueOutput(side) end

---Get the redstone input signal strength for a specific side.
---@param side ComputerSide
---@return number
function redstone.getAnalogInput(side) end

---Get the redstone input signal strength for a specific side.
---@param side ComputerSide
---@return number
function redstone.getAnalogueInput(side) end

---Turn channels of the bundled cable output on a specific side on or off: the channels named in states change, the others stay as they are.
---@param side ComputerSide
---@param states table<integer, boolean> Keyed by dye id (white 0 … black 15, Minecraft's ids, not positions).
function redstone.setBundledOutput(side, states) end

---Turn all 16 channels of the bundled cable output on a specific side on or off.
---@param side ComputerSide
---@param on boolean
function redstone.setAllBundledOutput(side, on) end

---Get the bundled cable output for a specific side.
---@param side ComputerSide
---@return table<integer, boolean> # Keyed by dye id (0–15).
function redstone.getBundledOutput(side) end

---Get the bundled cable input for a specific side.
---@param side ComputerSide
---@return table<integer, boolean> # Keyed by dye id (0–15).
function redstone.getBundledInput(side) end

return redstone
