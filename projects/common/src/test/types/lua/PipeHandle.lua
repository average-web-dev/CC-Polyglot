---@meta

---One direction of a TTY (stdin, stdout or stderr), as seen by scripts.
---@class PipeHandle
---@field end fun(self: PipeHandle) Close the pipe: readers get end of input once the buffered data is read.
local PipeHandle = {}

---The id of this pipe, as carried by the pipe_data and pipe_readable events.
---@return number
function PipeHandle:getId() end

---Wait until data is available and return it: everything buffered up to the next end of input.
---@return string|nil
function PipeHandle:read() end

---Return what can be read now, without waiting.
---@return string|nil
function PipeHandle:tryRead() end

---Write text.
---@param data string
---@return boolean
function PipeHandle:write(data) end

---Write bytes, taken as Latin-1, one character each (the terminal's character set); as write otherwise.
---@param data string
---@return boolean
function PipeHandle:write(data) end

---Whether the pipe holds its capacity or more (a writer should wait for it to drain).
---@return boolean
function PipeHandle:isFull() end

---How many characters the pipe buffers before it is full.
---@return number
function PipeHandle:getCapacity() end

---Wait until the pipe is no longer full (or has ended).
function PipeHandle:waitDrain() end

---Queue a pipe_drain event for this pipe once it is no longer full, without waiting.
---@return boolean
function PipeHandle:notifyDrain() end

---Queue a pipe_readable event for this pipe once something can be read, without waiting.
---@return boolean
function PipeHandle:notifyReadable() end

---Tell the pipe that the pipe_data event it pushed last has been handled, so it pushes the next one.
function PipeHandle:acknowledge() end

---Start or stop pushing what becomes readable as pipe_data events (data, or null at end of input) to this computer, instead of keeping it for read.
---@param flowing boolean
function PipeHandle:setFlowing(flowing) end

---Whether data is pushed as pipe_data events.
---@return boolean
function PipeHandle:isFlowing() end

---Whether the pipe was closed with end.
---@return boolean
function PipeHandle:isEnded() end

---The number of characters waiting to be read.
---@return number
function PipeHandle:getBuffered() end
