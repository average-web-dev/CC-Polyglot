-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `internal/popen`: Lua's `io.popen` and `os.execute` (20.L L7 B3), a command line run through `bash -c` as
--- `child_process.execSync` runs it. `os.execute` waits for it with the caller's streams; `io.popen` gives one of its
--- pipes as a file (B2's), whose `close` waits for it. Both report as Lua 5.2 does: true, or nil, then "exit" and the
--- exit status or "signal" and the signal's number. `child_process` is for the rest: both pipes, signals, a TTY.

local child_process = require("child_process")
local Signal = require("system").Signal

local M = {}

local BASH = "/rom/bin/bash"

--- Lua's three results for how a command ended.
local function ended(code, signal)
    if signal ~= nil then return nil, "signal", Signal[signal] end
    if code == 0 then return true, "exit", 0 end
    return nil, "exit", code
end

--- Run `command` through bash and wait for it, with this program's streams. Without a command: true, a shell exists.
function M.execute(command)
    if command == nil then return true end
    if type(command) ~= "string" then
        error("bad argument #1 to 'execute' (string expected, got " .. type(command) .. ")", 2)
    end
    local result, err = child_process.spawnSync(BASH, { "-c", command }, { stdio = "inherit" })
    if result == nil then return nil, tostring(err), 1 end
    return ended(result.status, result.signal)
end

--- Run `command` through bash with one end of a pipe as a file: its output to read ("r", the default) or its input to
--- write ("w"); its other streams are this program's. Closing the file waits for the command.
function M.popen(command, mode)
    if type(command) ~= "string" then
        error("bad argument #1 to 'popen' (string expected, got " .. type(command) .. ")", 2)
    end
    mode = mode or "r"
    if mode ~= "r" and mode ~= "w" then error("bad argument #2 to 'popen' (invalid mode)", 2) end
    local stdio = mode == "r" and { "inherit", "pipe", "inherit" } or { "pipe", "inherit", "inherit" }
    local child, err = child_process.spawn(BASH, { "-c", command }, { stdio = stdio })
    if child == nil then return nil, tostring(err) end
    local file = mode == "r" and child.stdout or child.stdin
    local closeFile = file.close
    -- Lua's pclose: close the pipe, then wait for the command and say how it ended.
    file.close = function(self)
        closeFile(self)
        child:_waitExit()
        return ended(child.exitCode, child.signalCode)
    end
    return file
end

return M
