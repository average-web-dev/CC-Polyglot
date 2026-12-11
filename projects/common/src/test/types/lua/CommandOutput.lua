---@meta

---What a command printed, when it succeeded.
---@class CommandOutput
---@field stdout string The command's messages, one line each, every line ending with a newline.
---@field stderr string The command's error messages, in the same form.
---@field affected number The number of "affected" objects (the definition varies from command to command).
