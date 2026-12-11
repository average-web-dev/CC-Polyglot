---@meta

---The printer peripheral allows printing text onto pages.
---@class PrinterPeripheral: IPeripheral
---@field type "printer"
local PrinterPeripheral = {}

---Writes text to the current page.
---@param text string
function PrinterPeripheral:write(text) end

---Returns the current position of the cursor on the page.
---@return CursorPosition
function PrinterPeripheral:getCursorPos() end

---Sets the position of the cursor on the page.
---@param pos CursorPosition
function PrinterPeripheral:setCursorPos(pos) end

---Returns the size of the current page.
---@return PageSize
function PrinterPeripheral:getPageSize() end

---Starts printing a new page.
---@return boolean
---@return string|nil
function PrinterPeripheral:newPage() end

---Finalizes printing of the current page and outputs it to the tray.
---@return boolean
---@return string|nil
function PrinterPeripheral:endPage() end

---Sets the title of the current page.
---@param title? string
function PrinterPeripheral:setPageTitle(title) end

---Returns the amount of ink left in the printer.
---@return number
function PrinterPeripheral:getInkLevel() end

---Returns the amount of paper left in the printer.
---@return number
function PrinterPeripheral:getPaperLevel() end
