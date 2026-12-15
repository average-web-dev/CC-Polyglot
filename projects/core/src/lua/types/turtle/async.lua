-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta turtle/async

---`turtle` in a task (JS's `turtle/promises`): a command waits in the task, so the process's other tasks go on
---while the turtle works.
---@class TurtleAsyncModule
local turtle = {}

---Move the turtle forward one block.
---@return boolean
function turtle.forward() end

---Move the turtle backwards one block.
---@return boolean
function turtle.back() end

---Move the turtle up one block.
---@return boolean
function turtle.up() end

---Move the turtle down one block.
---@return boolean
function turtle.down() end

---Rotate the turtle 90 degrees to the left.
---@return boolean
function turtle.turnLeft() end

---Rotate the turtle 90 degrees to the right.
---@return boolean
function turtle.turnRight() end

---The direction the turtle faces in the world: north, south, east or west, as a vector ({ x: 0, y: 0, z: -1 } is north).
---@return DirectionVector
function turtle.getFacing() end

---Break the block in front of the turtle with the item in a hand, as a player's left click does.
---@param hand? TurtleSide
---@param options? DigOptions
---@return boolean
function turtle.dig(hand, options) end

---Attempt to break the block above the turtle.
---@param hand? TurtleSide
---@param options? DigOptions
---@return boolean
function turtle.digUp(hand, options) end

---Attempt to break the block below the turtle.
---@param hand? TurtleSide
---@param options? DigOptions
---@return boolean
function turtle.digDown(hand, options) end

---Right-click in front of the turtle with the item in a hand, as a player does.
---@param hand? TurtleSide
---@param options? UseOptions
---@return boolean
function turtle.use(hand, options) end

---Right-click the block above the turtle.
---@param hand? TurtleSide
---@param options? UseOptions
---@return boolean
function turtle.useUp(hand, options) end

---Right-click the block below the turtle.
---@param hand? TurtleSide
---@param options? UseOptions
---@return boolean
function turtle.useDown(hand, options) end

---Drop the currently selected stack into the inventory in front of the turtle, or as an item into the world if there is no inventory.
---@param count? number
---@return number
function turtle.drop(count) end

---Drop the currently selected stack into the inventory above the turtle, or as an item into the world if there is no inventory.
---@param count? number
---@return number
function turtle.dropUp(count) end

---Drop the currently selected stack into the inventory below the turtle, or as an item into the world if there is no inventory.
---@param count? number
---@return number
function turtle.dropDown(count) end

---Change the currently selected slot.
---@param slot number Counts from 1.
function turtle.select(slot) end

---Get the number of items in the given slot.
---@param slot? number Counts from 1.
---@return number
function turtle.getItemCount(slot) end

---Get the remaining number of items which may be stored in this stack.
---@param slot? number Counts from 1.
---@return number
function turtle.getItemSpace(slot) end

---Check if there is a solid block in front of the turtle.
---@return boolean
function turtle.detect() end

---Check if there is a solid block above the turtle.
---@return boolean
function turtle.detectUp() end

---Check if there is a solid block below the turtle.
---@return boolean
function turtle.detectDown() end

---Check if the block in front of the turtle is equal to the item in the currently selected slot.
---@return boolean
function turtle.compare() end

---Check if the block above the turtle is equal to the item in the currently selected slot.
---@return boolean
function turtle.compareUp() end

---Check if the block below the turtle is equal to the item in the currently selected slot.
---@return boolean
function turtle.compareDown() end

---Attack the entity in front of the turtle with the item in a hand, as a player's left click does: with the item's attack damage and enchantments (Sharpness, Fire Aspect, Looting), and the item wears as the server's tool_durability says.
---@param hand? TurtleSide
---@return boolean
function turtle.attack(hand) end

---Attack the entity above the turtle.
---@param hand? TurtleSide
---@return boolean
function turtle.attackUp(hand) end

---Attack the entity below the turtle.
---@param hand? TurtleSide
---@return boolean
function turtle.attackDown(hand) end

---Suck an item from the inventory in front of the turtle, or from an item floating in the world.
---@param count? number
---@return number
function turtle.suck(count) end

---Suck an item from the inventory above the turtle, or from an item floating in the world.
---@param count? number
---@return number
function turtle.suckUp(count) end

---Suck an item from the inventory below the turtle, or from an item floating in the world.
---@param count? number
---@return number
function turtle.suckDown(count) end

---Get the amount of energy (Forge Energy) this turtle currently holds.
---@return number
function turtle.getEnergy() end

---Determine whether this turtle consumes energy to move.
---@return boolean
function turtle.isEnergyNeeded() end

---Light one item in the turtle's burner.
---@return number
function turtle.burn() end

---Move items from the selected slot into the turtle's burner.
---@param count? number
---@return number
function turtle.fillBurner(count) end

---Move items from the turtle's burner into the selected slot: an empty bucket that a lava bucket left, a charged battery, fuel that is not needed.
---@param count? number
---@return number
function turtle.emptyBurner(count) end

---Get what the turtle's burner holds and does: the item in its slot, the flame, the mode for energy items.
---@return BurnerState
function turtle.getBurner() end

---Set what the burner does with an item that holds energy (a battery) in its slot: "charge" charges it from the turtle (at most the turtle's discharge rate per tick), "discharge" empties it into the turtle (at most the turtle's charge rate), "off" (the default) leaves it alone.
---@param mode "charge"|"discharge"|"off"
function turtle.setBurnerMode(mode) end

---Compare the item in the currently selected slot to the item in another slot.
---@param slot number Counts from 1.
---@return boolean
function turtle.compareTo(slot) end

---Move an item from the selected slot to another one.
---@param slot number Counts from 1.
---@param count? number
---@return number
---@return string|nil
function turtle.transferTo(slot, count) end

---The number of slots in the turtle's inventory: 9 on a normal turtle, 16 on an advanced one.
---@return number
function turtle.getInventorySize() end

---Get the currently selected slot.
---@return number # Counts from 1.
function turtle.getSelectedSlot() end

---Get the maximum amount of energy (Forge Energy) this turtle can hold.
---@return number
function turtle.getEnergyCapacity() end

---Get the amount of fuel (Forge Energy) a single movement consumes.
---@return number
function turtle.getEnergyPerMovement() end

---Set how much Forge Energy (FE/t) this turtle accepts from the given side when charged by an adjacent block.
---@param side ComputerSide
---@param rate number
function turtle.setChargeRate(side, rate) end

---Get how much Forge Energy (FE/t) this turtle accepts from the given side.
---@param side ComputerSide
---@return number
function turtle.getChargeRate(side) end

---Set how much Forge Energy (FE/t) this turtle emits to the given side when discharged by an adjacent block.
---@param side ComputerSide
---@param rate number
function turtle.setDischargeRate(side, rate) end

---Get how much Forge Energy (FE/t) this turtle emits to the given side.
---@param side ComputerSide
---@return number
function turtle.getDischargeRate(side) end

---Get this turtle's maximum charge rate (FE/t), from the server config for its kind (normal or advanced) and its upgrades.
---@return number
function turtle.getMaxChargeRate() end

---Get this turtle's maximum discharge rate (FE/t), from the server config for its kind (normal or advanced) and its upgrades.
---@return number
function turtle.getMaxDischargeRate() end

---Push energy out of this turtle into the energy store of the block on the given side.
---@param side ComputerSide
---@param amount number
---@return number
function turtle.transferEnergy(side, amount) end

---Pull energy from the energy store of the block on the given side into this turtle.
---@param side ComputerSide
---@param amount number
---@return number
function turtle.absorbEnergy(side, amount) end

---Plug the item in the selected slot in as a module: a modem, a speaker, a compass, a crafting table, or any item that holds items, fluids or energy (a shulker box, a tank, a battery; a tool that holds something is only its store there).
---@param slot? number Counts from 1.
---@return string
function turtle.equipModule(slot) end

---Take a module out, by its device name, into the selected slot (or the next one with room; dropped if the inventory is full).
---@param name string
---@return boolean
function turtle.unequipModule(name) end

---Take the module in a module slot out into the selected slot (or the next one with room; dropped if the inventory is full).
---@param slot number Counts from 1.
---@return boolean
function turtle.unequipModule(slot) end

---The turtle's modules, by slot; empty slots are left out.
---@return ModuleInfo[]
function turtle.getModules() end

---Put an item from the inventory into a hand: the selected (or given) slot and the hand swap their items, whole stacks, as a player swaps with their hand.
---@param hand TurtleSide
---@param slot? number Counts from 1.
---@return ItemDetail|nil
function turtle.equip(hand, slot) end

---Take the item out of a hand into the selected slot (or the next one with room; dropped if the inventory is full).
---@param hand TurtleSide
---@return boolean
function turtle.unequip(hand) end

---The details of the item in a hand, with its wear for a tool.
---@param hand TurtleSide
---@return ItemDetail|nil
function turtle.getHand(hand) end

---Whether the turtle has hands: whether one of its upgrades is the mechanical hand.
---@return boolean
function turtle.hasHands() end

---Whether the turtle has a crafting grid: whether one of its upgrades is the crafting upgrade (a crafting table).
---@return boolean
function turtle.hasCrafting() end

---What the crafting grid holds.
---@return table<number, ItemBasicDetail>|nil
function turtle.getGrid() end

---Move items from the selected slot into a slot of the crafting grid, where they stack with the same item.
---@param gridSlot number Counts from 1.
---@param count? number
---@return number
function turtle.toGrid(gridSlot, count) end

---Move items from a slot of the crafting grid into the selected slot, or the next ones with room.
---@param gridSlot number Counts from 1.
---@param count? number
---@return number
function turtle.fromGrid(gridSlot, count) end

---Move everything in the crafting grid into the inventory, from the selected slot on.
---@return number
function turtle.clearGrid() end

---Craft with the items in the crafting grid, as a crafting table does with the same pattern.
---@param count? number
---@return boolean
function turtle.craft(count) end

---Whether the item in a hand digs what a pickaxe digs: a pickaxe (minecraft:pickaxes), a mining tool (c:tools/mining_tool), or another tool that harvests stone (another mod's drill).
---@param hand TurtleSide
---@return boolean
function turtle.isMiningTool(hand) end

---Whether the item in an inventory slot is a mining tool, as isMiningTool(hand) would say once it is in a hand.
---@param slot number Counts from 1.
---@return boolean
function turtle.isMiningTool(slot) end

---Whether the item in a hand is a tool (a pickaxe, a sword, shears, another mod's drill).
---@param hand TurtleSide
---@return boolean
function turtle.isTool(hand) end

---Whether the item in an inventory slot is a tool, as isTool(hand) would say once it is in a hand.
---@param slot number Counts from 1.
---@return boolean
function turtle.isTool(slot) end

---Get information about the block in front of the turtle.
---@return BlockDetail|nil
---@return string|nil
function turtle.inspect() end

---Get information about the block above the turtle.
---@return BlockDetail|nil
---@return string|nil
function turtle.inspectUp() end

---Get information about the block below the turtle.
---@return BlockDetail|nil
---@return string|nil
function turtle.inspectDown() end

---Get information about the entity in front of the turtle: the one attack would hit.
---@return EntityDetail|nil
---@return string|nil
function turtle.inspectEntity() end

---Get information about the entity above the turtle.
---@return EntityDetail|nil
---@return string|nil
function turtle.inspectEntityUp() end

---Get information about the entity below the turtle.
---@return EntityDetail|nil
---@return string|nil
function turtle.inspectEntityDown() end

---Get information about the items in the given slot.
---@param slot? number Counts from 1.
---@param detailed? boolean
---@return ItemDetail|nil
function turtle.getItemDetail(slot, detailed) end

---Pull energy from the block on `side` until `amount` FE arrived or nothing moves any more (the source is dry, the
---turtle full or the rate 0), so it never hangs. Returns the energy absorbed.
---@param side ComputerSide
---@param amount integer
---@return integer
function turtle.absorbUntil(side, amount) end

---Push energy into the block on `side` until `amount` FE arrived or nothing moves any more. Returns the energy moved.
---@param side ComputerSide
---@param amount integer
---@return integer
function turtle.transferUntil(side, amount) end

---Fill the turtle's energy store from the block on `side`; returns the energy absorbed.
---@param side ComputerSide
---@return integer
function turtle.chargeToFull(side) end

---Empty the turtle's energy store into the block on `side`; returns the energy transferred.
---@param side ComputerSide
---@return integer
function turtle.drainEmpty(side) end

return turtle
