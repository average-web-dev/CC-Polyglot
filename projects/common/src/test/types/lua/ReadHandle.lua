---@meta

---A file handle opened for reading with dev.averagewebdev.ccpolyglot.core.apis.FSAPI.open.
---@class ReadHandle
local ReadHandle = {}

---Read a number of bytes from this file.
---@return string|number|nil
---@overload fun(count: number): string|nil
function ReadHandle:read() end

---Read the remainder of the file.
---@return string|nil
function ReadHandle:readAll() end

---Read a line from the file.
---@param withTrailing? boolean
---@return string|nil
function ReadHandle:readLine(withTrailing) end

---Seek to a new position within the file, changing where bytes are written to.
---@param whence? string
---@param offset? number
---@return number
function ReadHandle:seek(whence, offset) end

---Close this file, freeing any resources it uses.
function ReadHandle:close() end
