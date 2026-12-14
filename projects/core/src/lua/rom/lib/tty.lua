-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `tty`: Node's tty module for CC TTYs (tty.ts in Lua): the TTY streams, a TTY object, the input decoder and the
--- escape sequences. Positions count from 1 (Q25).

local keys = require("internal/keys")
local stream = require("internal/stream")

local tty = {
    ReadStream = stream.TtyReadStream,
    WriteStream = stream.TtyWriteStream,
    TTY = stream.TTY,
    CSI = require("internal/csi"),
    Key = keys.Key,
    InputType = keys.InputType,
    MouseAction = keys.MouseAction,
    MouseButton = keys.MouseButton,
    decodeInput = keys.decodeInput,
    --- The flags of the kitty keyboard protocol, for `CSI.pushKeyboardFlags` (added up).
    KeyboardFlag = {
        --- Escape codes for keys that are ambiguous otherwise: Esc, Alt/Ctrl+key, the keypad.
        DISAMBIGUATE = 1,
        --- Report repeats and releases.
        REPORT_EVENT_TYPES = 2,
        --- Report the shifted key too.
        REPORT_ALTERNATE_KEYS = 4,
        --- Every key as an escape code, also text keys, Enter, Tab, Backspace and modifier keys.
        REPORT_ALL_KEYS = 8,
        --- With REPORT_ALL_KEYS: the text a key types, as part of its escape code.
        REPORT_TEXT = 16,
    },
}

--- Whether `fd` (0, 1, 2: `process.stdin`, `stdout`, `stderr`) is a TTY, not a pipe or a file.
function tty.isatty(fd)
    if fd ~= 0 and fd ~= 1 and fd ~= 2 then return false end
    local name = fd == 0 and "stdin" or fd == 1 and "stdout" or "stderr"
    return process[name].isTTY == true
end

return tty
