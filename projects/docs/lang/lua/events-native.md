<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Native events

## alarm {#alarm}

```lua
local system = require('system')

local dusk = system.setAlarm(18)
system.on('alarm', function(id)
    if id == dusk then print('Lights on!') end
end)
```

## computer_command {#computer_command}

```lua
local system = require('system')

-- /ccpolyglot queue #3 open north
system.on('computer_command', function(...) print('Command: ' .. table.concat({ ... }, ' ')) end)
```

## console_show {#console_show}

```lua
local system = require('system')

system.on('console_show', function(console) print('Console ' .. console .. ' is on the screen now.') end)
```

## disk {#disk}

```lua
local system = require('system')

system.on('disk', function(side) print('A disk was inserted into the drive on the ' .. side .. '.') end)
```

## disk_eject {#disk_eject}

```lua
local system = require('system')

system.on('disk_eject', function(side) print('The disk on the ' .. side .. ' was taken out.') end)
```

## file_transfer {#file_transfer}

```lua
local system = require('system')
local fs = require('fs')

system.on('file_transfer', function(files)
    for _, file in ipairs(files:getFiles()) do
        fs.writeFileSync('/home/' .. file:getName(), file:readAll() or '')
        file:close()
    end
end)
```

## http_check {#http_check}

```lua
local system = require('system')

system.on('http_check', function(url, ok, reason)
    print(ok and (url .. ' may be fetched') or (url .. ': ' .. reason))
end)
```

## http_failure {#http_failure}

```lua
local system = require('system')

system.on('http_failure', function(id, url, reason, response)
    io.stderr:write(url .. ' failed: ' .. reason .. '\n')
    if response then response:close() end
end)
```

## http_success {#http_success}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    print(url .. ': ' .. response:getResponseCode().code)
    response:close()
end)
```

## modem_message {#modem_message}

```lua
local system = require('system')
local util = require('util')

system.on('modem_message', function(side, channel, replyChannel, message, distance)
    print(string.format('On %d via %s, %s blocks away: %s', channel, side, tostring(distance), util.inspect(message)))
end)
```

## monitor_resize {#monitor_resize}

```lua
local system = require('system')

system.on('monitor_resize', function(side) print('The monitor on the ' .. side .. ' changed its size: redraw.') end)
```

## monitor_touch {#monitor_touch}

```lua
local system = require('system')

system.on('monitor_touch', function(side, x, y, pixelX, pixelY)
    print(string.format('Touched %s at cell %d,%d (pixel %d,%d)', side, x, y, pixelX, pixelY))
end)
```

## peripheral {#peripheral}

```lua
local system = require('system')

system.on('peripheral', function(id) print('New device: ' .. id) end)
```

## peripheral_detach {#peripheral_detach}

```lua
local system = require('system')

system.on('peripheral_detach', function(id) print('Device gone: ' .. id) end)
```

## pipe_data {#pipe_data}

```lua
local system = require('system')

system.on('pipe_data', function(pipe, data)
    if data == nil then print('pipe ' .. pipe .. ' ended') end
end)
```

## pipe_drain {#pipe_drain}

```lua
local system = require('system')

system.on('pipe_drain', function(pipe) print('pipe ' .. pipe .. ' has room again') end)
```

## pipe_readable {#pipe_readable}

```lua
local system = require('system')

system.on('pipe_readable', function(pipe) print('pipe ' .. pipe .. ' can be read') end)
```

## player_attack {#player_attack}

```lua
local system = require('system')

system.on('player_attack', function(slot, item, sneaking, target)
    if target == nil then print('A swing into the air')
    elseif target.kind == 'entity' then print('Hit a ' .. target.entity.name) end
end)
```

## player_burning {#player_burning}

```lua
local player = require('player')
local system = require('system')

-- Slot 39 is the chest slot (slots count from 1).
system.on('player_burning', function(burning) player.swapItems(21, 39) end)
```

## player_damage {#player_damage}

```lua
local system = require('system')

system.on('player_damage', function(amount, source, attacker, health)
    if health < 6 then print(('Low health after %g damage from %s!'):format(amount, attacker or source)) end
end)
```

## player_effect {#player_effect}

```lua
local system = require('system')

system.on('player_effect', function(name, change, amplifier, duration)
    if change == 'removed' then print(name .. ' wore off') else print(name, amplifier + 1, duration / 20) end
end)
```

## player_inventory {#player_inventory}

```lua
local system = require('system')

system.on('player_inventory', function(slots) print('changed: ' .. table.concat(slots, ', ')) end)
```

## player_use {#player_use}

```lua
local system = require('system')

system.on('player_use', function(hand, slot, item, sneaking, target)
    if sneaking and target and target.kind == 'block' then print(target.block.name, target.distance) end
end)
```

## pocket_action {#pocket_action}

```lua
local system = require('system')

system.on('pocket_action', function(action, label) print('Action ' .. action .. ': ' .. label) end)
```

## redstone {#redstone}

```lua
local system = require('system')

system.on('redstone', function(side, strength)
    if side == 'back' and strength > 0 then print('The lever behind is on.') end
end)
```

## speaker_audio_empty {#speaker_audio_empty}

```lua
local system = require('system')

system.on('speaker_audio_empty', function(side) print('The speaker on the ' .. side .. ' wants more audio.') end)
```

## task_complete {#task_complete}

```lua
local system = require('system')

system.on('task_complete', function(id, success, result)
    if not success then io.stderr:write('Task ' .. id .. ' failed: ' .. tostring(result) .. '\n') end
end)
```

## terminate {#terminate}

```lua
local system = require('system')

-- Programs usually catch SIGINT instead; terminate is the raw event behind it.
system.on('terminate', function(tty) print('Ctrl+C on TTY ' .. tty) end)
```

## timer {#timer}

```lua
local system = require('system')

local id = system.startTimer(1)
system.on('timer', function(fired)
    if fired == id then print('One second.') end
end)
```

## tty_resize {#tty_resize}

```lua
local system = require('system')

system.on('tty_resize', function(tty) print('TTY ' .. tty .. ' has a new size.') end)
```

## tty_suspend {#tty_suspend}

```lua
local system = require('system')

system.on('tty_suspend', function(tty) print('Ctrl+Z on TTY ' .. tty) end)
```

## turtle_burner {#turtle_burner}

```lua
local system = require('system')

system.on('turtle_burner', function() print('Something went into the burner.') end)
```

## turtle_burnt {#turtle_burnt}

```lua
local system = require('system')

system.on('turtle_burnt', function(fuel, energy, source) print(fuel .. ' from the ' .. source .. ' gave ' .. energy .. ' FE.') end)
```

## turtle_inventory {#turtle_inventory}

```lua
local system = require('system')

system.on('turtle_inventory', function() print('The inventory changed.') end)
```

## turtle_tool_broken {#turtle_tool_broken}

```lua
local system = require('system')

system.on('turtle_tool_broken', function(side, item) print('The ' .. item .. ' on the ' .. side .. ' broke.') end)
```

## unhandled_rejection {#unhandled_rejection}

```lua
local system = require('system')

system.on('unhandled_rejection', function(err) io.stderr:write('Unhandled: ' .. tostring(err) .. '\n') end)
```

## websocket_closed {#websocket_closed}

```lua
local system = require('system')

system.on('websocket_closed', function(id, url, reason, code)
    print(url .. ' closed (' .. tostring(code or 'no code') .. '): ' .. (reason or ''))
end)
```

## websocket_failure {#websocket_failure}

```lua
local system = require('system')

system.on('websocket_failure', function(id, url, reason) io.stderr:write('Could not connect to ' .. url .. ': ' .. reason .. '\n') end)
```

## websocket_message {#websocket_message}

```lua
local system = require('system')

system.on('websocket_message', function(id, url, message, binary)
    print(binary and (#message .. ' bytes') or message)
end)
```

## websocket_success {#websocket_success}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket) websocket:send('hello') end)
```

## TransferredFiles.getFiles {#TransferredFiles.getFiles}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    for _, file in ipairs(files:getFiles()) do print(file:getName()) end
end)
```

## TransferredFile.getName {#TransferredFile.getName}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    for _, file in ipairs(files:getFiles()) do print('Received ' .. file:getName()) end
end)
```

## TransferredFile.read {#TransferredFile.read}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    local file = files:getFiles()[1]
    print(file:read())   -- the first byte, as a number
    file:close()
end)
```

## TransferredFile.readAll {#TransferredFile.readAll}

```lua
local system = require('system')
local fs = require('fs')

system.on('file_transfer', function(files)
    for _, file in ipairs(files:getFiles()) do
        fs.writeFileSync('/home/' .. file:getName(), file:readAll() or '')
        file:close()
    end
end)
```

## TransferredFile.readLine {#TransferredFile.readLine}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    local file = files:getFiles()[1]
    local line = file:readLine()
    while line do
        print(line)
        line = file:readLine()
    end
    file:close()
end)
```

## TransferredFile.seek {#TransferredFile.seek}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    local file = files:getFiles()[1]
    local size = file:seek('end')   -- the position at the end: the size
    file:seek('set')
    print(file:getName() .. ': ' .. size .. ' bytes')
    file:close()
end)
```

## TransferredFile.close {#TransferredFile.close}

```lua
local system = require('system')

system.on('file_transfer', function(files)
    for _, file in ipairs(files:getFiles()) do file:close() end   -- ignore them
end)
```

## HttpResponseHandle.getResponseCode {#HttpResponseHandle.getResponseCode}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    local status = response:getResponseCode()
    print(status.code .. ' ' .. status.message)   -- "200 OK"
    response:close()
end)
```

## HttpResponseHandle.getResponseHeaders {#HttpResponseHandle.getResponseHeaders}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    for _, header in ipairs(response:getResponseHeaders()) do print(header[1] .. ': ' .. header[2]) end
    response:close()
end)
```

## HttpResponseHandle.read {#HttpResponseHandle.read}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    print(response:read())   -- the first byte, as a number
    response:close()
end)
```

## HttpResponseHandle.readAll {#HttpResponseHandle.readAll}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    print(response:readAll())
    response:close()
end)
```

## HttpResponseHandle.readLine {#HttpResponseHandle.readLine}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    print('First line: ' .. tostring(response:readLine()))
    response:close()
end)
```

## HttpResponseHandle.seek {#HttpResponseHandle.seek}

```lua
local system = require('system')

system.on('http_success', function(id, url, response)
    response:readAll()
    response:seek('set')   -- read it again from the start
    print(response:readLine())
    response:close()
end)
```

## HttpResponseHandle.close {#HttpResponseHandle.close}

```lua
local system = require('system')

system.on('http_success', function(id, url, response) response:close() end)
```

## WebsocketHandle.id {#WebsocketHandle.id}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket) print(websocket.id == id) end)   -- true
```

## WebsocketHandle.receive {#WebsocketHandle.receive}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket)
    local result = websocket:receive(5)   -- wait at most 5 seconds
    print(result.success and result.message or result.reason)
end)
```

## WebsocketHandle.send {#WebsocketHandle.send}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket)
    websocket:send('{"hello":"server"}')
    websocket:send('\1\2\3', true)   -- a binary frame
end)
```

## WebsocketHandle.close {#WebsocketHandle.close}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket) websocket:close(1000, 'bye') end)
```

## WebsocketHandle.getResponseHeaders {#WebsocketHandle.getResponseHeaders}

```lua
local system = require('system')
local util = require('util')

system.on('websocket_success', function(id, url, websocket) print(util.inspect(websocket:getResponseHeaders())) end)
```

## WebsocketHandle.tryReceive {#WebsocketHandle.tryReceive}

```lua
local system = require('system')

-- For a connection opened with { queue = true }, received messages are kept until taken.
system.on('websocket_success', function(id, url, websocket)
    local kept = websocket:tryReceive()
    if kept then print(kept.message) end
end)
```

## WebsocketHandle.getCloseStatus {#WebsocketHandle.getCloseStatus}

```lua
local system = require('system')

system.on('websocket_success', function(id, url, websocket)
    system.on('websocket_closed', function(closedId)
        if closedId == id then
            local status = websocket:getCloseStatus()
            print(status.code, status.reason)
        end
    end)
end)
```
