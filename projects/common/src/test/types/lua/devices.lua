---@meta

---@class PocketEquipmentDevice: IPeripheral, AbstractFluidMethods, AbstractInventoryMethods, PocketInventoryExtras, PocketTankExtras
---@field type "pocket_equipment"

---@class TurtleModuleDevice: IPeripheral, AbstractFluidMethods, AbstractInventoryMethods, EquipmentFluidExchange, EquipmentInventoryExtras, EquipmentTankExtras
---@field type "turtle_module"

---The device types (`peripheral.find("monitor")`): type → the class of its methods.
---@class PeripheralTypeMap
---@field charger PocketChargerPeripheral
---@field command CommandBlockPeripheral
---@field compass CompassPeripheral
---@field computer ComputerPeripheral
---@field drive DiskDrivePeripheral
---@field energy_storage AbstractEnergyMethods
---@field fluid_storage AbstractFluidMethods
---@field inventory AbstractInventoryMethods
---@field modem ModemPeripheral
---@field monitor MonitorPeripheral
---@field pocket_equipment PocketEquipmentDevice
---@field printer PrinterPeripheral
---@field redstone_relay RedstoneRelayPeripheral
---@field speaker SpeakerPeripheral
---@field turtle TurtlePeripheral
---@field turtle_module TurtleModuleDevice
---@field workbench CraftingTablePeripheral
