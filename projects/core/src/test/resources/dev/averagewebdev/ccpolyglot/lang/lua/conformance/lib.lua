-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- What the conformance programs share (put in front of each program): the suite is the parent, pid 0.
local kernel = require("internal/kernel")
local conformance = require("conformance")
local PARENT = 0
local args = { ... }

local function reply(data) kernel.send(PARENT, data) end
local function receive() return kernel.receive().data end

--- The program found something wrong: say why and end with 1.
local function fail(message)
    printError(message)
    os.exit(1)
end

-- The prelude ends here.
