---@meta internal/fs

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---Interact with the computer's filesystem.
---@class FSAPI
local fs = {}

---Read the entire contents of a file.
---@param path string
---@param options? table|nil
---@return string
---@overload fun(path: string, options: any): string
---@overload fun(path: string, options?: any): string
function fs.readFile(path, options) end

---Write data to a file, replacing it if it already exists.
---@param path string
---@param data string|number[]
---@param options? any
function fs.writeFile(path, data, options) end

---Append data to a file, creating it if it does not exist.
---@param path string
---@param data string|number[]
---@param options? any
function fs.appendFile(path, data, options) end

---List the entries of a directory.
---@param path string
---@param options any
---@return any[]
---@overload fun(path: string, options?: any): string[]
function fs.readdir(path, options) end

---Create a directory.
---@param path string
---@param options? any
---@return string|nil
function fs.mkdir(path, options) end

---Remove an empty directory.
---@param path string
---@param options? any
function fs.rmdir(path, options) end

---Delete a file or directory.
---@param path string
---@param options? any
function fs.rm(path, options) end

---Delete a file.
---@param path string
function fs.unlink(path) end

---Rename (move) a file or directory.
---@param oldPath string
---@param newPath string
function fs.rename(oldPath, newPath) end

---Copy a single file.
---@param src string
---@param dest string
---@param mode? number
function fs.copyFile(src, dest, mode) end

---Copy a file or directory tree.
---@param src string
---@param dest string
---@param options? any
function fs.cp(src, dest, options) end

---Returns true if the path exists.
---@param path string
---@return boolean
function fs.exists(path) end

---Check that a path is accessible.
---@param path string
---@param mode? number
function fs.access(path, mode) end

---Returns a Node-style Stats object for a path.
---@param path string
---@param options any
---@return any
---@overload fun(path: string, options?: any): any
function fs.stat(path, options) end

---Returns a Node-style Stats object for a path.
---@param path string
---@param options any
---@return any
---@overload fun(path: string, options?: any): any
function fs.lstat(path, options) end

---Resolve a path to its canonical absolute form (removing ., .. and duplicate separators).
---@param path string
---@param options? any
---@return string
function fs.realpath(path, options) end

---CC extension: the name of the mount a path lives on, or null if the path does not exist.
---@param path string
---@return string|nil
function fs.getDrive(path) end

---CC extension: the free space on the mount a path lives on, in bytes, or "unlimited".
---@param path string
---@return number|"unlimited"
function fs.getFreeSpace(path) end

---CC extension: the total capacity of the mount a path lives on, in bytes, or null for read-only mounts (such as the ROM).
---@param path string
---@return number|nil
function fs.getCapacity(path) end

---CC extension: whether the path lives on a read-only mount.
---@param path string
---@return boolean
function fs.isReadOnly(path) end

return fs
