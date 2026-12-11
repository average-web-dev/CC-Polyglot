---@meta

---Information about an entity (commands.getEntities()).
---@class EntityDetail
---@field name string The entity type's id, e.g. "minecraft:cow".
---@field displayName? string The entity's name; only in the full details.
---@field tags? table<string, true> Every tag id of the entity's type; only in the full details.
---@field health? number The health of a living entity.
---@field maxHealth? number The maximum health of a living entity.
---@field [string] any Fields added by other mods' detail providers.
