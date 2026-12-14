-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The computer's hostname (/etc/hostname) and the static host table (/etc/hosts), as internal/hostname.ts. The
--- hostname is the first line of /etc/hostname; without one it is the label (blanks become `-`) or `computer-<id>`.
--- /etc/hosts has one entry per line: `<computer id> <name> [alias…]`, `#` starts a comment.

local system = require("system")
local fs = require("fs")
local errors = require("internal/errors")

local M = {}

M.HOSTNAME_FILE = "/etc/hostname"
M.HOSTS_FILE = "/etc/hosts"

local VALID = "^[A-Za-z0-9][A-Za-z0-9._-]*$"

--- Whether `name` can be a hostname: not a computer id, `localhost` or the broadcast address.
function M.isValidHostname(name)
    if type(name) ~= "string" or #name > 63 or not string.find(name, VALID) then return false end
    local key = string.lower(name)
    return not string.find(name, "^%d+$") and key ~= "localhost" and key ~= "broadcast"
end

local function trim(text)
    return string.match(text, "^%s*(.-)%s*$")
end

local function firstLine(file)
    local ok, text = pcall(fs.readFileSync, file, "utf8")
    if not ok then return nil end
    for line in string.gmatch(text, "[^\n]+") do
        local trimmed = trim(line)
        if trimmed ~= "" and string.sub(trimmed, 1, 1) ~= "#" then return trimmed end
    end
    return nil
end

--- The computer's hostname.
function M.hostname()
    local stored = firstLine(M.HOSTNAME_FILE)
    if stored ~= nil and M.isValidHostname(stored) then return stored end
    local label = system.getComputerLabel()
    if label ~= nil then
        local name = string.gsub(trim(label), "%s+", "-")
        if M.isValidHostname(name) then return name end
    end
    return "computer-" .. system.getComputerID()
end

--- Store a hostname in /etc/hostname.
function M.setHostname(name)
    if not M.isValidHostname(name) then
        errors.raise(errors.new("TypeError", nil, tostring(name) .. ": invalid hostname", 2))
    end
    fs.mkdirSync("/etc", { recursive = true })
    fs.writeFileSync(M.HOSTNAME_FILE, name .. "\n")
end

--- The entries of /etc/hosts: lower-case name → computer id (the first entry for a name wins).
function M.hosts()
    local table_ = {}
    local ok, text = pcall(fs.readFileSync, M.HOSTS_FILE, "utf8")
    if not ok then return table_ end
    for line in string.gmatch(text .. "\n", "(.-)\n") do
        local fields = {}
        for field in string.gmatch(string.gsub(line, "#.*", ""), "%S+") do fields[#fields + 1] = field end
        if #fields >= 2 and string.find(fields[1], "^%d+$") then
            for i = 2, #fields do
                local key = string.lower(fields[i])
                if table_[key] == nil then table_[key] = tonumber(fields[1]) end
            end
        end
    end
    return table_
end

return M
