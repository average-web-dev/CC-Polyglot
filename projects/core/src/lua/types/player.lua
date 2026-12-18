-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta player

---The player carrying the pocket computer: their items, what they look at, their state, and acting as them. Slots
---count from 1: 1–9 the hotbar, 10–36 the rest, 37–40 the armour (feet to head), 41 the offhand.
---@class PlayerModule
local player = {}

---The number of slots of the player's inventory: 41.
---@return number
function player.size() end

---List the player's items: basic details by slot, only for slots that hold something.
---@return table<number, ItemBasicDetail>
function player.list() end

---Detailed information about the item in one of the player's slots.
---@param slot number
---@return ItemDetail|nil
function player.getItemDetail(slot) end

---Which slots the player's hands are, and where the pocket computer is.
---@return PlayerHands
function player.getHands() end

---What the player looks at: the block or entity under their crosshair, within their reach, as they see it.
---@return PlayerTarget|nil
function player.inspect() end

---The player's state: health, hunger, air, fire, effects. Needs the player upgrade.
---@return PlayerState
function player.getState() end

---List the items inside an item container in one of the player's slots. Needs the player upgrade.
---@param slot number
---@return table<number, ItemBasicDetail>|nil
function player.listContainer(slot) end

---Detailed information about an item inside an item container in one of the player's slots. Needs the player upgrade.
---@param slot number
---@param inner number
---@return ItemDetail|nil
function player.getContainerItemDetail(slot, inner) end

---Charge an item of the player from the pocket computer's batteries. Needs the charger upgrade.
---@param slot number
---@param limit? number
---@return number
function player.chargeItem(slot, limit) end

---Take energy from an item of the player into the pocket computer's batteries. Needs the charger upgrade.
---@param slot number
---@param limit? number
---@return number
function player.dischargeItem(slot, limit) end

---Charge the items in the player's hands every tick. Needs the charger upgrade to switch on.
---@param enabled boolean
function player.setAutoCharge(enabled) end

---Whether the items in the player's hands are charged every tick.
---@return boolean
function player.isAutoCharge() end

---Move items from one of the player's slots to another. Needs the player upgrade and full player access.
---@param from number
---@param to number
---@param limit? number
---@return number
---@return string|nil
function player.moveItem(from, to, limit) end

---Swap the items of two of the player's slots. Needs the player upgrade and full player access.
---@param first number
---@param second number
---@return boolean
---@return string|nil
function player.swapItems(first, second) end

---Drop items from one of the player's slots, as the player throws them. Needs the player upgrade and full player access.
---@param slot number
---@param count? number
---@return number
---@return string|nil
function player.dropItem(slot, count) end

---Move items from one of the player's slots into an item container in another slot. Needs the player upgrade and full
---player access.
---@param slot number
---@param from number
---@param limit? number
---@param inner? number
---@return number
---@return string|nil
function player.pushToContainer(slot, from, limit, inner) end

---Move items out of an item container in one of the player's slots into the player's inventory. Needs the player
---upgrade and full player access.
---@param slot number
---@param inner number
---@param limit? number
---@param to? number
---@return number
---@return string|nil
function player.pullFromContainer(slot, inner, limit, to) end

---What the pocket computer's crafting grid holds, by grid slot (1–9, row by row), or nil without the crafting upgrade.
---Needs the player upgrade.
---@return table<number, ItemBasicDetail>|nil
function player.getGrid() end

---Move items from one of the player's slots into a slot of the crafting grid. Needs the player upgrade and full player
---access.
---@param slot number
---@param gridSlot number
---@param count? number
---@return number
---@return string|nil
function player.toGrid(slot, gridSlot, count) end

---Move items from a slot of the crafting grid into the player's inventory, or into the player's slot `slot`. Needs the
---player upgrade and full player access.
---@param gridSlot number
---@param count? number
---@param slot? number
---@return number
---@return string|nil
function player.fromGrid(gridSlot, count, slot) end

---Move everything in the crafting grid into the player's inventory. Needs the player upgrade and full player access.
---@return number
---@return string|nil
function player.clearGrid() end

---Craft with the items in the crafting grid; the results go into the player's inventory. Needs the player upgrade and
---full player access.
---@param count? number
---@return boolean
---@return string|nil
function player.craft(count) end

---Use an item as the player themself on what they look at. Needs the player upgrade, full player access and the
---pocket computer in one of the player's hands.
---@param slot? number
---@param options? PlayerUseOptions
---@return boolean
---@return string|nil
function player.use(slot, options) end

return player
