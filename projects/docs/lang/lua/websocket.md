<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# websocket

## connect {#connect}

```lua
local websocket = require('websocket')

local ws, err = websocket.connect('wss://example.com/chat')
if not ws then error(err) end
```

## WebSocketOptions {#WebSocketOptions}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat', {
    headers = { authorization = 'Bearer token' }, timeout = 5,
}))
```

## WebSocketConnection {#WebSocketConnection}

```lua
-- One task reads while another sends, with websocket/async.
local async = require('async')
local ws = assert(require('websocket/async').connect('wss://example.com/chat'))
async.run(function()
    while true do
        local message = ws:receive()
        if not message then break end
        print(message)
    end
end)
ws:send('hello')
```

## WebSocketConnection.url {#WebSocketConnection.url}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
print(ws.url)   -- wss://example.com/chat
```

## WebSocketConnection.headers {#WebSocketConnection.headers}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
print(ws.headers['sec-websocket-protocol'])
```

## WebSocketConnection.rawheaders {#WebSocketConnection.rawheaders}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
for _, header in ipairs(ws.rawheaders) do print(header[1], header[2]) end
```

## WebSocketConnection.send {#WebSocketConnection.send}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
ws:send('hello')
ws:send('\0\1\2', 'binary')
```

## WebSocketConnection.receive {#WebSocketConnection.receive}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
local message, opcode = ws:receive(10)
if message then print(opcode, message) else print(opcode.code) end   -- opcode is the error here
```

## WebSocketConnection.close {#WebSocketConnection.close}

```lua
local ws = assert(require('websocket').connect('wss://example.com/chat'))
local clean, code, reason = ws:close(1000, 'bye')
```
