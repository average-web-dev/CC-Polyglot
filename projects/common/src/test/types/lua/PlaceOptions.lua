---@meta

---Options for place, placeUp and placeDown.
---@class PlaceOptions
---@field text? string When placing a sign, set its contents to this text.
---@field look? DirectionVector Place as if the turtle looked this way, like a player looking in that direction: any vector but the zero vector (e.g. Vector.EAST, or { x: 1, y: 0, z: -1 } for north-east). The block decides what that means, as for a player: a furnace faces back at the turtle, stairs face away, a standing sign turns in 16 steps. Defaults to where the turtle looks (forwards, or up / down).
