---@meta

---The basic information about an item, as inventory list() returns it.
---@class ItemBasicDetail
---@field name string The item id, e.g. "minecraft:dirt".
---@field count number The number of items.
---@field nbt? string A hash of the item's non-default components, so otherwise identical stacks can be told apart.
---@field [string] any Fields added by other mods' detail providers.
