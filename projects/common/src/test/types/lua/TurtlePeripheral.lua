---@meta

---A turtle wrapped as a device by a computer or turtle next to it (or on its wired network).
---@class TurtlePeripheral: IPeripheral
---@field type "turtle"
local TurtlePeripheral = {}

---Get the turtle's upgrade slots and the upgrades in them.
---@return TurtleSlots
function TurtlePeripheral:getUpgrades() end

---Get the turtle's module slots and the modules in them.
---@return TurtleSlots
function TurtlePeripheral:getModules() end

---Get what the turtle's hands hold, with the wear of a tool, as the turtle's own turtle.getHand(hand) reports it.
---@return HandItems|nil
function TurtlePeripheral:getHands() end

---Get the turtle's crafting grid and what it holds.
---@return TurtleSlots|nil
function TurtlePeripheral:getGrid() end

---Get what the turtle's burner holds and does, as the turtle's own turtle.getBurner() reports it.
---@return BurnerState
function TurtlePeripheral:getBurner() end

---Move the upgrade in a slot to another inventory.
---@param slot number Counts from 1.
---@param toName string
---@param toSlot? number Counts from 1.
---@return number
function TurtlePeripheral:pushUpgrade(slot, toName, toSlot) end

---Move an upgrade for turtles from another inventory into an upgrade slot.
---@param fromName string
---@param fromSlot number Counts from 1.
---@param slot? number Counts from 1.
---@return number
function TurtlePeripheral:pullUpgrade(fromName, fromSlot, slot) end

---Move the module in a slot to another inventory.
---@param slot number Counts from 1.
---@param toName string
---@param toSlot? number Counts from 1.
---@return number
function TurtlePeripheral:pushModule(slot, toName, toSlot) end

---Move a module from another inventory into a module slot.
---@param fromName string
---@param fromSlot number Counts from 1.
---@param slot? number Counts from 1.
---@return number
function TurtlePeripheral:pullModule(fromName, fromSlot, slot) end

---Move items out of one of the turtle's hands to another inventory.
---@param hand TurtleSide
---@param toName string
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function TurtlePeripheral:pushHand(hand, toName, limit, toSlot) end

---Move items from another inventory into one of the turtle's hands, which holds a stack of anything but items that need aiming (a bow, a crossbow, a trident, anything thrown).
---@param fromName string
---@param fromSlot number Counts from 1.
---@param hand TurtleSide
---@param limit? number
---@return number
function TurtlePeripheral:pullHand(fromName, fromSlot, hand, limit) end

---Move items out of a slot of the turtle's crafting grid to another inventory.
---@param gridSlot number Counts from 1.
---@param toName string
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function TurtlePeripheral:pushGrid(gridSlot, toName, limit, toSlot) end

---Move items from another inventory into a slot of the turtle's crafting grid.
---@param fromName string
---@param fromSlot number Counts from 1.
---@param gridSlot number Counts from 1.
---@param limit? number
---@return number
function TurtlePeripheral:pullGrid(fromName, fromSlot, gridSlot, limit) end

---Move items out of the burner to another inventory.
---@param toName string
---@param limit? number
---@param toSlot? number Counts from 1.
---@return number
function TurtlePeripheral:pushBurner(toName, limit, toSlot) end

---Move fuel or an item that holds energy from another inventory into the burner.
---@param fromName string
---@param fromSlot number Counts from 1.
---@param limit? number
---@return number
function TurtlePeripheral:pullBurner(fromName, fromSlot, limit) end

---Turn the other computer on.
function TurtlePeripheral:turnOn() end

---Shutdown the other computer.
function TurtlePeripheral:shutdown() end

---Reboot or turn on the other computer.
function TurtlePeripheral:reboot() end

---Get the other computer's ID.
---@return number
function TurtlePeripheral:getID() end

---Determine if the other computer is on.
---@return boolean
function TurtlePeripheral:isOn() end

---Get the other computer's label.
---@return string|nil
function TurtlePeripheral:getLabel() end
