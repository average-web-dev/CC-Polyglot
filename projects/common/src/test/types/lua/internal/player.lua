---@meta internal/player

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---The player carrying the pocket computer (#104 P5): their items, what they look at, their state, and acting as them.
---@class PlayerAPI
local player = {}

---The number of slots of the player's inventory: 41 (36 for the hotbar and the rest, 4 for the armour, 1 for the offhand).
---@return number
function player.size() end

---List the player's items: a map with an entry for each slot that holds something, with some basic information (the item's name, the count and the hash of its components).
---@return table<number, ItemBasicDetail>
function player.list() end

---Detailed information about the item in one of the player's slots: durability, energy, what it holds, its components.
---@param slot number Counts from 1.
---@return ItemDetail|nil
function player.getItemDetail(slot) end

---Which slots the player's hands are, and where the pocket computer is.
---@return PlayerHands
function player.getHands() end

---What the player looks at: the block or entity under their crosshair, within their reach, as they see it.
---@return PlayerTarget|nil
function player.inspect() end

---The player's state: health, hunger, air, fire, effects.
---@return PlayerState
function player.getState() end

---Charge an item of the player from the pocket computer's batteries.
---@param slot number Counts from 1.
---@param limit? number
---@return number
function player.chargeItem(slot, limit) end

---Take energy from an item of the player into the pocket computer's batteries.
---@param slot number Counts from 1.
---@param limit? number
---@return number
function player.dischargeItem(slot, limit) end

---Charge the items in the player's hands every tick, as much as they and the pocket computer's batteries allow.
---@param enabled boolean
function player.setAutoCharge(enabled) end

---Whether the items in the player's hands are charged every tick.
---@return boolean
function player.isAutoCharge() end

---List the items inside an item that holds items in one of the player's slots (a shulker box, another mod's backpack), as list does for the player.
---@param slot number Counts from 1.
---@return table<number, ItemBasicDetail>|nil
function player.listContainer(slot) end

---Detailed information about an item inside an item container in one of the player's slots.
---@param slot number Counts from 1.
---@param inner number Counts from 1.
---@return ItemDetail|nil
function player.getContainerItemDetail(slot, inner) end

---Move items from one of the player's slots to another: into an empty slot or onto the same item.
---@param from number Counts from 1.
---@param to number Counts from 1.
---@param limit? number
---@return number
---@return string|nil
function player.moveItem(from, to, limit) end

---Swap the items of two of the player's slots, as a player swaps armour or a tool.
---@param first number Counts from 1.
---@param second number Counts from 1.
---@return boolean
---@return string|nil
function player.swapItems(first, second) end

---Drop items from one of the player's slots, as the player throws them.
---@param slot number Counts from 1.
---@param count? number
---@return number
---@return string|nil
function player.dropItem(slot, count) end

---Move items from one of the player's slots into an item container in another slot (a shulker box, a backpack).
---@param slot number Counts from 1.
---@param from number Counts from 1.
---@param limit? number
---@param inner? number Counts from 1.
---@return number
---@return string|nil
function player.pushToContainer(slot, from, limit, inner) end

---Move items out of an item container in one of the player's slots into the player's inventory.
---@param slot number Counts from 1.
---@param inner number Counts from 1.
---@param limit? number
---@param to? number Counts from 1.
---@return number
---@return string|nil
function player.pullFromContainer(slot, inner, limit, to) end

---What the pocket computer's crafting grid holds.
---@return table<number, ItemBasicDetail>|nil
function player.getGrid() end

---Move items from one of the player's slots into a slot of the crafting grid, where they stack with the same item.
---@param slot number Counts from 1.
---@param gridSlot number Counts from 1.
---@param count? number
---@return number
---@return string|nil
function player.toGrid(slot, gridSlot, count) end

---Move items from a slot of the crafting grid into the player's inventory.
---@param gridSlot number Counts from 1.
---@param count? number
---@param slot? number Counts from 1.
---@return number
---@return string|nil
function player.fromGrid(gridSlot, count, slot) end

---Move everything in the crafting grid into the player's inventory; what does not fit stays in the grid.
---@return number
---@return string|nil
function player.clearGrid() end

---Craft with the items in the crafting grid, as a crafting table does with the same pattern.
---@param count? number
---@return boolean
---@return string|nil
function player.craft(count) end

---Use an item as the player themself on what they look at (inspect): shear a sheep, milk a cow, place a block, press a button.
---@param slot? number Counts from 1.
---@param options? PlayerUseOptions
---@return boolean
---@return string|nil
function player.use(slot, options) end

return player
