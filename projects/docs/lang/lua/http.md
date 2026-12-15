<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# http

## request {#request}

```lua
local http = require('http')
local json = require('json')

local body, status = http.request('https://example.com/data.json')
if not body then error(status) end           -- status is the error here
if status == 200 then print(json.decode(body).name) end

-- A POST, waiting in a task with http/async:
local async = require('async')
local httpAsync = require('http/async')
async.run(function()
    print(httpAsync.request({
        url = 'https://example.com/api', method = 'POST', body = json.encode({ a = 1 }),
        headers = { ['content-type'] = 'application/json' }, timeout = 10,
    }))
end)
```

## parseContentType {#parseContentType}

```lua
local http = require('http')

local kind, subtype, params = http.parseContentType('text/html; charset=UTF-8')
print(kind, subtype, params.charset)   -- text  html  UTF-8
```

## HttpOptions {#HttpOptions}

```lua
local http = require('http')

local body = http.request({ url = 'https://example.com/', headers = { accept = 'text/html' }, redirect = false })
```

## HttpResponse {#HttpResponse}

```lua
local http = require('http')

local response = assert(http.request({ url = 'https://example.com/big.txt', stream = true }))
for line in response:lines() do print(line) end
response:close()
```

## HttpResponse.status {#HttpResponse.status}

```lua
local response = assert(require('http').request({ url = 'https://example.com/', stream = true }))
print(response.status)   -- 200
response:close()
```

## HttpResponse.statusText {#HttpResponse.statusText}

```lua
local response = assert(require('http').request({ url = 'https://example.com/', stream = true }))
print(response.statusText)   -- OK
response:close()
```

## HttpResponse.headers {#HttpResponse.headers}

```lua
local response = assert(require('http').request({ url = 'https://example.com/', stream = true }))
print(response.headers['content-type'])
response:close()
```

## HttpResponse.rawheaders {#HttpResponse.rawheaders}

```lua
local http = require('http')

local body, status, headers, statusText, rawheaders = http.request('https://example.com/login')
for _, header in ipairs(rawheaders or {}) do
    if header[1] == 'set-cookie' then print('cookie: ' .. header[2]) end   -- each cookie on its own
end
```

## HttpResponse.read {#HttpResponse.read}

```lua
local response = assert(require('http').request({ url = 'https://example.com/data.bin', stream = true }))
local header = response:read(4)   -- the first four bytes
local rest = response:read('a')
response:close()
```

## HttpResponse.lines {#HttpResponse.lines}

```lua
local response = assert(require('http').request({ url = 'https://example.com/list.txt', stream = true }))
for line in response:lines() do print(line) end
response:close()
```

## HttpResponse.close {#HttpResponse.close}

```lua
local response = assert(require('http').request({ url = 'https://example.com/', stream = true }))
print(response:read('l'))
response:close()
```
