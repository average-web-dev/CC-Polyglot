<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rs

## getSides {#getSides}

```lua
local rs = require('rs')

for _, side in ipairs(rs.getSides()) do print(side, rs.getInput(side)) end
```

## setOutput {#setOutput}

```lua
local rs = require('rs')

rs.setOutput('back', true)   -- power the block behind
```

## getOutput {#getOutput}

```lua
local rs = require('rs')

print(rs.getOutput('back'))
```

## getInput {#getInput}

```lua
local rs = require('rs')

if rs.getInput('left') then print('the lever is on') end
```

## setAnalogOutput {#setAnalogOutput}

```lua
local rs = require('rs')

rs.setAnalogOutput('top', 7)   -- strength 0–15
```

## setAnalogueOutput {#setAnalogueOutput}

```lua
local rs = require('rs')

rs.setAnalogueOutput('top', 15)
```

## getAnalogOutput {#getAnalogOutput}

```lua
local rs = require('rs')

print(rs.getAnalogOutput('top'))
```

## getAnalogueOutput {#getAnalogueOutput}

```lua
local rs = require('rs')

print(rs.getAnalogueOutput('top'))
```

## getAnalogInput {#getAnalogInput}

```lua
local rs = require('rs')

print('comparator says ' .. rs.getAnalogInput('front'))
```

## getAnalogueInput {#getAnalogueInput}

```lua
local rs = require('rs')

print(rs.getAnalogueInput('front'))
```

## setBundledOutput {#setBundledOutput}

```lua
local rs = require('rs')

local WHITE, RED = 0, 14   -- dye ids, not positions
rs.setBundledOutput('back', { [RED] = true, [WHITE] = false })
```

## setAllBundledOutput {#setAllBundledOutput}

```lua
local rs = require('rs')

rs.setAllBundledOutput('back', false)   -- every channel off
```

## getBundledOutput {#getBundledOutput}

```lua
local rs = require('rs')

local RED = 14
print(rs.getBundledOutput('back')[RED])
```

## getBundledInput {#getBundledInput}

```lua
local rs = require('rs')

local states = rs.getBundledInput('back')
for dye = 0, 15 do
    if states[dye] then print('channel ' .. dye .. ' is on') end
end
```
