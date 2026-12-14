<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# screen

## activate {#activate}

```lua
local screen = require('screen')

screen.activate()   -- the OS does this at boot
```

## isActive {#isActive}

```lua
local screen = require('screen')

print(screen.isActive())
```

## getConsoles {#getConsoles}

```lua
local screen = require('screen')

for i, tty in ipairs(screen.getConsoles()) do print(i, tty:getId()) end
```

## getConsole {#getConsole}

```lua
local screen = require('screen')

local tty = screen.getConsole(2)   -- the second console
```

## getConsoleCount {#getConsoleCount}

```lua
local screen = require('screen')

print(screen.getConsoleCount() .. ' consoles')
```

## getVisible {#getVisible}

```lua
local screen = require('screen')

print('console ' .. screen.getVisible() .. ' is shown')   -- from 1
```

## show {#show}

```lua
local screen = require('screen')

screen.show(2)   -- switch to the second console
```

## isColor {#isColor}

```lua
local screen = require('screen')

if screen.isColor() then print('an advanced computer') end
```
