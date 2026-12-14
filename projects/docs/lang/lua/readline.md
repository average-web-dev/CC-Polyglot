<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# readline

## Interface {#Interface}

```lua
local Interface = require('readline/async').Interface

local rl = Interface.new({ input = process.stdin, output = process.stdout })
local name = rl:question('Your name? ')   -- waits in the task
print('Hello, ' .. name .. '!')
rl:close()
```

## Interface.question {#Interface.question}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:question('Depth? ', function(answer)
    print('digging ' .. tonumber(answer) .. ' blocks')
    rl:close()
end)
```

## Interface.input {#Interface.input}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print(rl.input == process.stdin)   -- true
```

## Interface.output {#Interface.output}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl.output:write('drawn where the line is edited\n')
```

## Interface.terminal {#Interface.terminal}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
if not rl.terminal then print('reading lines from a pipe') end
```

## Interface.line {#Interface.line}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:write('dig 20')
print(rl.line)   -- dig 20
```

## Interface.cursor {#Interface.cursor}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:write('abc')
print(rl.cursor)   -- 4: after the third character, counted from 1
```

## Interface.history {#Interface.history}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', function()
    print('newest: ' .. tostring(rl.history[1]))
end)
```

## Interface.historySize {#Interface.historySize}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout, historySize = 100 })
print(rl.historySize)   -- 100
```

## Interface.historyIndex {#Interface.historyIndex}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl.historyIndex = 0   -- stop browsing the history (0: no entry shown)
```

## Interface.removeHistoryDuplicates {#Interface.removeHistoryDuplicates}

```lua
local readline = require('readline')

local rl = readline.createInterface({
    input = process.stdin, output = process.stdout, removeHistoryDuplicates = true,
})
print(rl.removeHistoryDuplicates)   -- true
```

## Interface.crlfDelay {#Interface.crlfDelay}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print(rl.crlfDelay)   -- 100: \r and \n within 100 ms are one line ending
```

## Interface.tabSize {#Interface.tabSize}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout, tabSize = 4 })
print(rl.tabSize)   -- 4
```

## Interface.completer {#Interface.completer}

```lua
local readline = require('readline')

local words = { 'dig', 'place', 'refuel' }
local rl = readline.createInterface({
    input = process.stdin, output = process.stdout,
    completer = function(line)
        local hits = {}
        for _, word in ipairs(words) do
            if word:sub(1, #line) == line then hits[#hits + 1] = word end
        end
        return hits, line
    end,
})
```

## Interface.isCompletionEnabled {#Interface.isCompletionEnabled}

```lua
local readline = require('readline')

local rl = readline.createInterface({
    input = process.stdin, output = process.stdout,
    completer = function(line) return { 'dig' }, line end,
})
rl.isCompletionEnabled = false   -- Tab inserts a tab for now
```

## Interface.closed {#Interface.closed}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:close()
print(rl.closed)   -- true
```

## Interface.paused {#Interface.paused}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:pause()
print(rl.paused)   -- true
```

## Interface.columns {#Interface.columns}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print('the line wraps at ' .. rl.columns .. ' columns')
```

## Interface.setPrompt {#Interface.setPrompt}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:setPrompt('turtle> ')
rl:prompt()
```

## Interface.getPrompt {#Interface.getPrompt}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print(rl:getPrompt())   -- '> '
```

## Interface.prompt {#Interface.prompt}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', function(line)
    print('you typed ' .. line)
    rl:prompt()
end)
rl:prompt()
```

## Interface.pause {#Interface.pause}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:pause()   -- a program run meanwhile gets the keys
rl:resume()
```

## Interface.resume {#Interface.resume}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:pause()
rl:resume()   -- read again
```

## Interface.write {#Interface.write}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:write('hello')   -- as if typed
rl:write(nil, { ctrlKey = true, code = require('tty').Key.KEY_U })   -- Ctrl+U clears it
```

## Interface.getCursorPos {#Interface.getCursorPos}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
local pos = rl:getCursorPos()
print(pos.cols, pos.rows)   -- 3 1: after the prompt '> ', counted from 1
```

## Interface.clearLine {#Interface.clearLine}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:clearLine()   -- start a new, empty line
```

## Interface.close {#Interface.close}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('close', function() print('bye') end)
rl:close()
```

## Interface.on {#Interface.on}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', function(line) print(line) end)
```

## Interface.addListener {#Interface.addListener}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:addListener('line', function(line) print(line) end)
```

## Interface.prependListener {#Interface.prependListener}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:prependListener('line', function() print('first') end)
```

## Interface.once {#Interface.once}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:once('line', function(line) print('the first line: ' .. line) end)
```

## Interface.prependOnceListener {#Interface.prependOnceListener}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:prependOnceListener('line', function() print('first, once') end)
```

## Interface.off {#Interface.off}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
local function onLine(line) print(line) end
rl:on('line', onLine)
rl:off('line', onLine)
```

## Interface.removeListener {#Interface.removeListener}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
local function onLine(line) print(line) end
rl:on('line', onLine)
rl:removeListener('line', onLine)
```

## Interface.removeAllListeners {#Interface.removeAllListeners}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:removeAllListeners('line')
```

## Interface.emit {#Interface.emit}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', function(line) print(line) end)
rl:emit('line', 'as if typed')
```

## Interface.listenerCount {#Interface.listenerCount}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print(rl:listenerCount('line'))   -- 0
```

## Interface.listeners {#Interface.listeners}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', print)
print(#rl:listeners('line'))   -- 1
```

## Interface.eventNames {#Interface.eventNames}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:on('line', print)
print(table.concat(rl:eventNames(), ', '))
```

## Interface.setMaxListeners {#Interface.setMaxListeners}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
rl:setMaxListeners(20)
```

## Interface.getMaxListeners {#Interface.getMaxListeners}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout })
print(rl:getMaxListeners())   -- 10
```

## createInterface {#createInterface}

```lua
local readline = require('readline')

local rl = readline.createInterface({ input = process.stdin, output = process.stdout, prompt = '$ ' })
rl:on('line', function(line)
    if line == 'exit' then rl:close() else rl:prompt() end
end)
rl:prompt()
```

## cursorTo {#cursorTo}

```lua
local readline = require('readline')

readline.cursorTo(process.stdout, 1, 1)   -- the top left
```

## moveCursor {#moveCursor}

```lua
local readline = require('readline')

readline.moveCursor(process.stdout, -2, 0)   -- two columns left
```

## clearLine {#clearLine}

```lua
local readline = require('readline')

readline.cursorTo(process.stdout, 1)
readline.clearLine(process.stdout, 0)
io.write('progress: 50%')
```

## clearScreenDown {#clearScreenDown}

```lua
local readline = require('readline')

readline.cursorTo(process.stdout, 1, 3)
readline.clearScreenDown(process.stdout)
```

## promises {#promises}

```lua
local readlineAsync = require('readline').async   -- readline/async

local rl = readlineAsync.createInterface({ input = process.stdin, output = process.stdout })
local answer = rl:question('Continue? ')
rl:close()
```
