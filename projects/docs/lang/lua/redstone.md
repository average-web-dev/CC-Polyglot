<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# redstone

## getSides {#getSides}

```lua
local redstone = require('redstone')

for _, side in ipairs(redstone.getSides()) do print(side, redstone.getInput(side)) end
```

## setOutput {#setOutput}

```lua
local redstone = require('redstone')

redstone.setOutput('back', true)   -- power the block behind
```

## getOutput {#getOutput}

```lua
local redstone = require('redstone')

print(redstone.getOutput('back'))
```

## getInput {#getInput}

```lua
local redstone = require('redstone')

if redstone.getInput('left') then print('the lever is on') end
```

## setAnalogOutput {#setAnalogOutput}

```lua
local redstone = require('redstone')

redstone.setAnalogOutput('top', 7)   -- strength 0–15
```

## setAnalogueOutput {#setAnalogueOutput}

```lua
local redstone = require('redstone')

redstone.setAnalogueOutput('top', 15)
```

## getAnalogOutput {#getAnalogOutput}

```lua
local redstone = require('redstone')

print(redstone.getAnalogOutput('top'))
```

## getAnalogueOutput {#getAnalogueOutput}

```lua
local redstone = require('redstone')

print(redstone.getAnalogueOutput('top'))
```

## getAnalogInput {#getAnalogInput}

```lua
local redstone = require('redstone')

print('comparator says ' .. redstone.getAnalogInput('front'))
```

## getAnalogueInput {#getAnalogueInput}

```lua
local redstone = require('redstone')

print(redstone.getAnalogueInput('front'))
```

## setBundledOutput {#setBundledOutput}

```lua
local redstone = require('redstone')

local WHITE, RED = 0, 14   -- dye ids, not positions
redstone.setBundledOutput('back', { [RED] = true, [WHITE] = false })
```

## setAllBundledOutput {#setAllBundledOutput}

```lua
local redstone = require('redstone')

redstone.setAllBundledOutput('back', false)   -- every channel off
```

## getBundledOutput {#getBundledOutput}

```lua
local redstone = require('redstone')

local RED = 14
print(redstone.getBundledOutput('back')[RED])
```

## getBundledInput {#getBundledInput}

```lua
local redstone = require('redstone')

local states = redstone.getBundledInput('back')
for dye = 0, 15 do
    if states[dye] then print('channel ' .. dye .. ' is on') end
end
```
