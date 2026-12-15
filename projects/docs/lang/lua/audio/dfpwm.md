<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio/dfpwm

## SAMPLE_RATE {#SAMPLE_RATE}

```lua
local dfpwm = require('audio/dfpwm')

-- one second of a 440 Hz tone
local samples = {}
for i = 1, dfpwm.SAMPLE_RATE do
    samples[i] = math.floor(math.sin(i * 2 * math.pi * 440 / dfpwm.SAMPLE_RATE) * 100)
end
```

## make_encoder {#make_encoder}

```lua
local dfpwm = require('audio/dfpwm')
local fs = require('fs')

local encoder = dfpwm.make_encoder()
local parts = {}
for block = 0, 9 do
    local samples = {}
    for i = 1, 4800 do samples[i] = math.floor(math.sin((block * 4800 + i) / 10) * 90) end
    parts[#parts + 1] = encoder(samples)   -- 4800 samples: 600 bytes
end
assert(fs.writeFile('/tone.dfpwm', table.concat(parts)))
```

## make_decoder {#make_decoder}

```lua
local dfpwm = require('audio/dfpwm')
local fs = require('fs')

local decoder = dfpwm.make_decoder()
local data = assert(fs.readFile('/home/music/theme.dfpwm'))
local loudest = 0
for start = 1, #data, 16 * 1024 do
    for _, sample in ipairs(decoder(data:sub(start, start + 16 * 1024 - 1))) do
        loudest = math.max(loudest, math.abs(sample))
    end
end
print('loudest sample: ' .. loudest)
```

## encode {#encode}

```lua
local dfpwm = require('audio/dfpwm')

local bytes = dfpwm.encode({ 0, 50, 100, 50, 0, -50, -100, -50 })
print(#bytes)   -- 1
```

## decode {#decode}

```lua
local dfpwm = require('audio/dfpwm')
local fs = require('fs')

local samples = dfpwm.decode(assert(fs.readFile('/home/music/theme.dfpwm')))
print(#samples / dfpwm.SAMPLE_RATE .. ' seconds')
```
