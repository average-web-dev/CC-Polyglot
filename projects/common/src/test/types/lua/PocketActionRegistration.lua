---@meta

---A registration.
---@class PocketActionRegistration
---@field action number The action, from 1 to 4.
---@field label string What the action does, for the player.
---@field fallback boolean Whether it gives way to a normal registration.
---@field pid number The process holding it.
---@field active boolean Whether a key press goes to it now (a fallback is not while a normal registration is there).
