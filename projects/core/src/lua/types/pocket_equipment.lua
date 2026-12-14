-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta

-- Written by hand like its TypeScript twin (`PocketEquipmentDevice` in types/peripheral.d.ts): the device has no
-- methods of its own yet, so no Java module declares it.

---An item equipped on a pocket computer (a shulker box, a tank, a battery). Its methods depend on what the item holds,
---as its `types` say: `inventory`, `fluid_storage`, `energy_storage`.
---@class PocketEquipmentDevice: IPeripheral, AbstractEnergyMethods, AbstractFluidMethods, AbstractInventoryMethods

---@class PeripheralTypeMap
---@field pocket_equipment PocketEquipmentDevice
