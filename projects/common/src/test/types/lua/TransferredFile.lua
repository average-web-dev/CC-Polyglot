---@meta

---A binary file handle that has been transferred to this computer.
---@class TransferredFile: ReadHandle
local TransferredFile = {}

---Get the name of this file being transferred.
---@return string
function TransferredFile:getName() end
