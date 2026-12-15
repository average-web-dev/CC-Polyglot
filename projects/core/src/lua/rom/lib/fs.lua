-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `fs`: the file system in LuaFileSystem's form (`attributes`, `dir`, `mkdir`, `rmdir`, `touch`, `currentdir`,
--- `chdir`) with Penlight's helpers (`readFile`, `writeFile`, `appendFile`, `exists`, `isFile`, `isDir`) and the CC
--- extensions (`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`). Every function blocks the process; `fs/async`
--- has the same ones waiting in a task. Files are opened with Lua's `io.open`.

local core = require("internal/fs_core")

return core.new(core.blocking)
