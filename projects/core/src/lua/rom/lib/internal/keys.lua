-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `internal/keys`: terminal input as keyboard, mouse and paste events (internal/keys.ts in Lua), over Java's decoder
--- (`internal/input`). Mouse positions count from 1 here (Q25), cells and pixels alike.

local native = require("internal/input")

local keys = {}

--- The physical keys (`event.code`, as the browser's KeyboardEvent.code): `if event.code == Key.ARROW_UP then …`.
keys.Key = {
    KEY_A = "KeyA", KEY_B = "KeyB", KEY_C = "KeyC", KEY_D = "KeyD", KEY_E = "KeyE", KEY_F = "KeyF", KEY_G = "KeyG",
    KEY_H = "KeyH", KEY_I = "KeyI", KEY_J = "KeyJ", KEY_K = "KeyK", KEY_L = "KeyL", KEY_M = "KeyM", KEY_N = "KeyN",
    KEY_O = "KeyO", KEY_P = "KeyP", KEY_Q = "KeyQ", KEY_R = "KeyR", KEY_S = "KeyS", KEY_T = "KeyT", KEY_U = "KeyU",
    KEY_V = "KeyV", KEY_W = "KeyW", KEY_X = "KeyX", KEY_Y = "KeyY", KEY_Z = "KeyZ", DIGIT_0 = "Digit0",
    DIGIT_1 = "Digit1", DIGIT_2 = "Digit2", DIGIT_3 = "Digit3", DIGIT_4 = "Digit4", DIGIT_5 = "Digit5",
    DIGIT_6 = "Digit6", DIGIT_7 = "Digit7", DIGIT_8 = "Digit8", DIGIT_9 = "Digit9", MINUS = "Minus",
    EQUAL = "Equal", BRACKET_LEFT = "BracketLeft", BRACKET_RIGHT = "BracketRight", BACKSLASH = "Backslash",
    SEMICOLON = "Semicolon", QUOTE = "Quote", BACKQUOTE = "Backquote", COMMA = "Comma", PERIOD = "Period",
    SLASH = "Slash", SPACE = "Space", ENTER = "Enter", TAB = "Tab", BACKSPACE = "Backspace", ESCAPE = "Escape",
    ARROW_UP = "ArrowUp", ARROW_DOWN = "ArrowDown", ARROW_LEFT = "ArrowLeft", ARROW_RIGHT = "ArrowRight",
    HOME = "Home", END = "End", PAGE_UP = "PageUp", PAGE_DOWN = "PageDown", INSERT = "Insert", DELETE = "Delete",
    F1 = "F1", F2 = "F2", F3 = "F3", F4 = "F4", F5 = "F5", F6 = "F6", F7 = "F7", F8 = "F8", F9 = "F9", F10 = "F10",
    F11 = "F11", F12 = "F12", F13 = "F13", F14 = "F14", F15 = "F15", F16 = "F16", F17 = "F17", F18 = "F18",
    F19 = "F19", F20 = "F20", F21 = "F21", F22 = "F22", F23 = "F23", F24 = "F24", F25 = "F25",
    NUMPAD_0 = "Numpad0", NUMPAD_1 = "Numpad1", NUMPAD_2 = "Numpad2", NUMPAD_3 = "Numpad3", NUMPAD_4 = "Numpad4",
    NUMPAD_5 = "Numpad5", NUMPAD_6 = "Numpad6", NUMPAD_7 = "Numpad7", NUMPAD_8 = "Numpad8", NUMPAD_9 = "Numpad9",
    NUMPAD_DECIMAL = "NumpadDecimal", NUMPAD_DIVIDE = "NumpadDivide", NUMPAD_MULTIPLY = "NumpadMultiply",
    NUMPAD_SUBTRACT = "NumpadSubtract", NUMPAD_ADD = "NumpadAdd", NUMPAD_ENTER = "NumpadEnter",
    NUMPAD_EQUAL = "NumpadEqual", SHIFT_LEFT = "ShiftLeft", SHIFT_RIGHT = "ShiftRight",
    CONTROL_LEFT = "ControlLeft", CONTROL_RIGHT = "ControlRight", ALT_LEFT = "AltLeft", ALT_RIGHT = "AltRight",
    META_LEFT = "MetaLeft", META_RIGHT = "MetaRight", CAPS_LOCK = "CapsLock", SCROLL_LOCK = "ScrollLock",
    NUM_LOCK = "NumLock", PRINT_SCREEN = "PrintScreen", PAUSE = "Pause", CONTEXT_MENU = "ContextMenu",
    UNIDENTIFIED = "Unidentified",

}

--- The kinds of input decodeInput returns (`input.type`).
keys.InputType = { KEY_DOWN = "keydown", KEY_UP = "keyup", MOUSE = "mouse", PASTE = "paste" }

--- What a mouse report says happened (`input.action`).
keys.MouseAction = { PRESS = "press", RELEASE = "release", DRAG = "drag", MOVE = "move", SCROLL = "scroll" }

--- The mouse buttons (`input.button`).
keys.MouseButton = { LEFT = "left", MIDDLE = "middle", RIGHT = "right" }

local MODIFIER_KEYS = {
    ShiftLeft = true, ShiftRight = true, ControlLeft = true, ControlRight = true,
    AltLeft = true, AltRight = true, MetaLeft = true, MetaRight = true,
}

--- Whether `code` is a modifier key (Shift, Control, Alt, Meta).
function keys.isModifierKey(code)
    return MODIFIER_KEYS[code] == true
end

--- How long a reader waits for the rest of a sequence a chunk of input ended in (one game tick, as keys.ts).
keys.SEQUENCE_TIMEOUT_MS = 50

--- The native's events with mouse positions from 1.
local function fromNative(inputs)
    for _, input in ipairs(inputs) do
        if input.type == "mouse" then
            input.x = input.x + 1
            input.y = input.y + 1
        end
    end
    return inputs
end

--- Decode terminal input into keyboard, mouse and paste events, in order (the counterpart of tty.CSI).
--- `options.mousePixels`: the terminal reports the mouse in pixels.
function keys.decodeInput(data, options)
    if data == "" then return {} end
    return fromNative(native.decode(data, options or {}))
end

--- Keys as a terminal traditionally sends them (kitty reports turned into legacy input; releases dropped).
function keys.toLegacy(data)
    return native.toLegacy(data)
end

--- The first input in `data` and how many characters it takes, or nil for no data (for readers that take one input
--- at a time, like Term:readInput).
function keys.decodeFirst(data, options)
    local first = native.decodeFirst(data, options or {})
    if first == nil then return nil end
    return fromNative({ first.input })[1], #data - #first.rest
end

--- Whether `data` starts with a sequence whose rest may not have arrived yet: "sequence", "paste" or nil.
function keys.incomplete(data)
    return native.incomplete(data)
end

--- Mouse reports removed, pastes without their brackets (for readers that only want text).
function keys.stripMouse(data)
    if not string.find(data, "\27[", 1, true) then return data end
    return native.stripMouse(data)
end

--- Whether `data` holds an SGR mouse report (the encoding that may be in pixels).
function keys.hasSgrMouse(data)
    return string.find(data, "\27[<", 1, true) ~= nil
end

--- A decoder for input that may arrive in pieces: an incomplete sequence at the end of a chunk is held back until
--- the next chunk completes it, or flush() takes it as it is.
local InputDecoder = {}
InputDecoder.__index = InputDecoder
keys.InputDecoder = InputDecoder

function InputDecoder.new()
    return setmetatable({ pending = "" }, InputDecoder)
end

--- The inputs in what was held back followed by `data`.
function InputDecoder:feed(data, options)
    local batch = native.decodeComplete(self.pending .. data, options or {})
    self.pending = batch.rest
    return fromNative(batch.inputs)
end

--- Whether what is held back is a sequence to stop waiting for (not a paste, which waits for its end).
function InputDecoder:timesOut()
    return self.pending ~= "" and native.incomplete(self.pending) ~= "paste"
end

--- Take what is held back as it is.
function InputDecoder:flush(options)
    local text = self.pending
    self.pending = ""
    return keys.decodeInput(text, options)
end

return keys
