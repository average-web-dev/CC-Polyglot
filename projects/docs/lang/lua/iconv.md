<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# iconv

## new {#new}

```lua
local iconv = require('iconv')

local cd = assert(iconv.new('utf-8', 'windows-1252'))
print(cd:iconv('caf\233 \128'))   -- café €
```

## convert {#convert}

```lua
local iconv = require('iconv')

local text = assert(iconv.convert('café', 'latin1', 'utf-8'))
print(#text)   -- 4: one byte per character
```

## IconvConverter {#IconvConverter}

```lua
local iconv = require('iconv')

local cd = assert(iconv.new('utf-8', 'utf-8', { fatal = true }))
print(cd.from, cd.to, cd.fatal)   -- utf-8  utf-8  true
```

## IconvConverter.to {#IconvConverter.to}

```lua
local iconv = require('iconv')

print(assert(iconv.new('CP1252', 'utf8')).to)   -- windows-1252
```

## IconvConverter.from {#IconvConverter.from}

```lua
local iconv = require('iconv')

print(assert(iconv.new('utf-8', 'Latin1')).from)   -- latin1
```

## IconvConverter.fatal {#IconvConverter.fatal}

```lua
local iconv = require('iconv')

local cd = assert(iconv.new('utf-8', 'utf-8', { fatal = true }))
if cd.fatal then print('invalid input gives an error') end
```

## IconvConverter.iconv {#IconvConverter.iconv}

```lua
local iconv = require('iconv')

-- UTF-8 that arrives in chunks: a character cut between two chunks comes out whole.
local cd = assert(iconv.new('utf-8', 'utf-8'))
io.write(cd:iconv('caf\195'))   -- caf
io.write(cd:iconv('\169!\n'))   -- é!
```

## IconvConverter.finish {#IconvConverter.finish}

```lua
local iconv = require('iconv')

local cd = assert(iconv.new('utf-8', 'utf-8', { fatal = true }))
cd:iconv('x\226\130')            -- an incomplete character at the end
print(cd:finish())               -- nil  TypeError: ...
```

## IconvOptions {#IconvOptions}

```lua
local iconv = require('iconv')

print(#iconv.convert('\239\187\191hi', 'utf-8', 'utf-8'))                    -- 2: the BOM is dropped
print(#iconv.convert('\239\187\191hi', 'utf-8', 'utf-8', { bom = 'keep' }))  -- 5
```
