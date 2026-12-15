---@meta internal/craftos_turtle

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---What only CraftOS needs of a turtle (#97 P3, Q12): CC's workbench crafted from the turtle's inventory, which ours does not.
---@class CraftOSTurtleAPI
local craftos_turtle = {}

---Craft from the inventory as CC's workbench did: the recipe lies in a 3 × 3 window of the inventory, with nothing outside it.
---@param limit? number
---@return boolean
function craftos_turtle.craft(limit) end

return craftos_turtle
