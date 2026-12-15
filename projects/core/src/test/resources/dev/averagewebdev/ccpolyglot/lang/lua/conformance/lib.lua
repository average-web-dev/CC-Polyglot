-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- What the conformance programs share (put in front of each program): the suite is the parent, pid 0.
local kernel = require("internal/kernel")
local conformance = require("conformance")
local async = require("async")
local loop = require("internal/loop")
local PARENT = 0
local args = { ... }

local function reply(data) kernel.send(PARENT, data) end
local function receive() return kernel.receive().data end

--- The program found something wrong: say why and end with 1.
local function fail(message)
    io.stderr:write(message, "\n")
    os.exit(1)
end

--- Keep the process alive (a ref'd timer).
local function keepAlive() require("timer").every(1000, function() end) end

--- conformance.delay without blocking the process: the value, once the native call settled.
local function delay(value)
    local err, result = async.await(1, loop.call, conformance.delay, value)
    if err then error(err, 0) end
    return result
end

-- The prelude ends here.
