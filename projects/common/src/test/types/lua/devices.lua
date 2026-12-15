---@meta

---@class PocketModuleDevice: IPeripheral, AbstractFluidMethods, AbstractInventoryMethods, PocketInventoryExtras, PocketTankExtras
---@field type "pocket_module"

---@class TurtleModuleDevice: IPeripheral, AbstractFluidMethods, AbstractInventoryMethods, EquipmentFluidExchange, EquipmentInventoryExtras, EquipmentTankExtras
---@field type "turtle_module"

---The device types (`peripheral.find("monitor")`): type → the class of its methods.
---@class PeripheralTypeMap
---@field command CommandBlockPeripheral
---@field compass CompassPeripheral
---@field computer ComputerPeripheral
---@field drive DiskDrivePeripheral
---@field energy_storage AbstractEnergyMethods
---@field fluid_storage AbstractFluidMethods
---@field inventory AbstractInventoryMethods
---@field modem ModemPeripheral
---@field monitor MonitorPeripheral
---@field pocket_module PocketModuleDevice
---@field printer PrinterPeripheral
---@field redstone_relay RedstoneRelayPeripheral
---@field speaker SpeakerPeripheral
---@field turtle TurtlePeripheral
---@field turtle_module TurtleModuleDevice
---@field workbench CraftingTablePeripheral
