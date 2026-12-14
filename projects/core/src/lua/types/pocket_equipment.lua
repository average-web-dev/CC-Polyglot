-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta

-- The generated device class (devices.lua) has the inventory methods and their extras; the fluid and energy methods
-- have no pocket extras yet, so no Java module names them for the pocket: this adds them to the class.

---An item equipped on a pocket computer (a shulker box, a tank, a battery). Its methods depend on what the item holds,
---as its `types` say: `inventory` (with `openInventory`), `fluid_storage`, `energy_storage`.
---@class PocketEquipmentDevice: AbstractEnergyMethods, AbstractFluidMethods
