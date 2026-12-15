---@meta internal/pocket

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---Control the current pocket computer: plug its modules in and out, find out which way it faces and take its action keys.
---@class PocketAPI
local pocket = {}

---Plug a module in: search the player's inventory for an item that is one (a modem, a speaker, a compass, or any item that holds items, fluids or energy: a shulker box, a tank, a battery), starting from the selected slot, then the offhand.
---@param slot? number Counts from 1.
---@return string
---@return string|nil
function pocket.equipModule(slot) end

---Take a module out, by its device name, into the player's inventory (dropped if it is full).
---@param name string
---@return boolean
---@return string|nil
function pocket.unequipModule(name) end

---Take the module in a module slot out into the player's inventory (dropped if it is full).
---@param slot number Counts from 1.
---@return boolean
---@return string|nil
function pocket.unequipModule(slot) end

---The pocket computer's modules, by slot; empty slots are left out.
---@return PocketModuleInfo[]
function pocket.getModules() end

---Which way the pocket computer faces: the way its holder looks.
---@return PocketFacing
function pocket.getFacing() end

---Take one of the pocket computer's four action keys ("Pocket Action 1" to "4" in the game's controls) for the calling process.
---@param action number
---@param label string
---@param options? PocketActionOptions
function pocket.registerAction(action, label, options) end

---Give up an action key the calling process holds, as a normal registration or a fallback.
---@param action number
---@return boolean
function pocket.unregisterAction(action) end

---The registered action keys, by action: for each, the normal registration and the fallback, if there are any.
---@return PocketActionRegistration[]
function pocket.getActions() end

---The energy the pocket computer carries: the sum of its batteries, the items with energy equipped in its slots (energy tools do not count).
---@return number
function pocket.getEnergy() end

---The most energy the pocket computer can carry: the summed capacity of its batteries.
---@return number
function pocket.getEnergyCapacity() end

return pocket
