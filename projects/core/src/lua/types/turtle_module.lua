-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta

-- The generated device class (devices.lua) has the inventory and fluid methods and their extras; the energy methods
-- have no turtle extras (a battery is part of the turtle's energy, #133), so no Java module names them for the turtle:
-- this adds them to the class.

---A turtle's module that holds items, fluids or energy (a shulker box, a tank, a battery). Its methods depend on what the
---item holds, as its `types` say: `inventory`, `fluid_storage`, `energy_storage`.
---@class TurtleModuleDevice: AbstractEnergyMethods
