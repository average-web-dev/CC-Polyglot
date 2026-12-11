---@meta internal/pty

---Meant for ROM library code (`/rom/lib`); programs use the public module around it.
---The engine-internal internal/pty module: creates virtual TTYs.
---@class PtyAPI
local pty = {}

---Create a virtual TTY: not attached to a device, its output is read from stdout/stderr and its input written to stdin.
---@param columns? number
---@param rows? number
---@return TtyHandle
function pty.create(columns, rows) end

---Create a pipe, as for a pipeline or a child's stdio: what is written to it is read at the other end, and end() closes it (readers get end of input once the buffered data is read).
---@param capacity? number
---@return PipeHandle
function pty.createPipe(capacity) end

return pty
