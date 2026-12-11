---@meta

---Disk drives are a peripheral which allow you to read and write to floppy disks and other "mountable media" (such as computers or turtles).
---@class DiskDrivePeripheral: IPeripheral
---@field type "drive"
local DiskDrivePeripheral = {}

---Returns whether a disk is currently inserted in the drive.
---@return boolean
function DiskDrivePeripheral:isDiskPresent() end

---Returns the label of the disk in the drive if available.
---@return string|nil
function DiskDrivePeripheral:getDiskLabel() end

---Sets or clears the label for a disk.
---@param label? string
function DiskDrivePeripheral:setDiskLabel(label) end

---Returns whether a disk with data is inserted.
---@return boolean
function DiskDrivePeripheral:hasData() end

---Returns the mount path for the inserted disk.
---@return string|nil
function DiskDrivePeripheral:getMountPath() end

---Mount this drive's disks somewhere else on this computer, e.g.
---@param path? string
---@return string|nil
function DiskDrivePeripheral:setMountPath(path) end

---Remove the mount of the inserted disk from this computer.
---@return boolean
function DiskDrivePeripheral:unmount() end

---Returns whether a disk with audio is inserted.
---@return boolean
function DiskDrivePeripheral:hasAudio() end

---Returns the title of the inserted audio disk.
---@return string|nil
function DiskDrivePeripheral:getAudioTitle() end

---Plays the audio in the inserted disk, if available.
function DiskDrivePeripheral:playAudio() end

---Stops any audio that may be playing.
function DiskDrivePeripheral:stopAudio() end

---Ejects any disk that may be in the drive.
function DiskDrivePeripheral:ejectDisk() end

---Returns the ID of the disk inserted in the drive.
---@return number|nil
function DiskDrivePeripheral:getDiskID() end
