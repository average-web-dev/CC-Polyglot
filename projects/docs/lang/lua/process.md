<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# process

## stdin {#stdin}

```lua
for line in process.stdin:lines() do   -- io.stdin; io.lines() reads it too
    print('you typed: ' .. line)
end
print('bye')   -- Ctrl+D ended the input
```

## stdout {#stdout}

```lua
process.stdout:write('Loading')   -- io.stdout; io.write writes to it too
for _ = 1, 3 do process.stdout:write('.') end
process.stdout:write('\n')
```

## stderr {#stderr}

```lua
process.stderr:write('miner: out of fuel\n')
process.exitCode = 1
```

## argv {#argv}

```lua
-- greet Steve Alex: Lua's own arg (and the chunk's ...) hold the arguments, arg[0] the program's path.
for _, name in ipairs(arg) do print('Hello, ' .. name .. '!') end
-- process.argv has them too: [1] the interpreter, [2] the program's path, [3] 'Steve', [4] 'Alex'.
print(process.argv[3] == arg[1])   -- true
```

## argv0 {#argv0}

```lua
print(process.argv0)   -- the same as process.argv[1]
```

## execArgv {#execArgv}

```lua
print(#process.execArgv)   -- 0: the shell passes no options of its own
```

## env {#env}

```lua
local home = process.env.HOME or '/home'
process.env.MINER_DEPTH = '32'   -- seen by the programs this one starts
print(home)
```

## platform {#platform}

```lua
print(process.platform)   -- "computercraft"
```

## pid {#pid}

```lua
local fs = require('fs')

fs.writeFile('/var/run/miner.pid', tostring(process.pid))
```

## ppid {#ppid}

```lua
print('Started by process ' .. process.ppid)
```

## exitCode {#exitCode}

```lua
local fs = require('fs')

if not fs.exists('/etc/miner.cfg') then
    process.stderr:write('No configuration.\n')
    process.exitCode = 1   -- the program ends normally, with code 1
end
```

## cwd {#cwd}

```lua
print('Working in ' .. process.cwd())
```

## chdir {#chdir}

```lua
local fs = require('fs')

process.chdir('/home/projects')
for name in fs.dir('.') do print(name) end
```

## exit {#exit}

```lua
local fs = require('fs')

if not fs.exists('/disk') then
    process.stderr:write('Insert a disk first.\n')
    process.exit(2)
end
```

## kill {#kill}

```lua
local fs = require('fs')

local pid = tonumber(assert(fs.readFile('/var/run/miner.pid')))
process.kill(pid, 'SIGTERM')
```

## on {#on}

```lua
local saved = 0
process.on('exit', function(code) print('Saved ' .. saved .. ' items, exit code ' .. code) end)
process.on('SIGINT', function()
    print('Stopping after this item.')
    process.exit(130)
end)
saved = saved + 1
```

## once {#once}

```lua
local timer = require('timer')

process.once('SIGINT', function() print('Press Ctrl+C again to quit.') end)
timer.after(10000, function() end)
```

## off {#off}

```lua
local function confirm() print('Not now: the turtle is moving.') end
process.on('SIGINT', confirm)
-- … the risky part …
process.off('SIGINT', confirm)
```

## listenerCount {#listenerCount}

```lua
if process.listenerCount('SIGINT') == 0 then print('Ctrl+C ends this program.') end
```

## nextTick {#nextTick}

```lua
process.nextTick(function() print('second') end)
print('first')
```

## hrtime {#hrtime}

```lua
local start = process.hrtime()
for i = 1, 100000 do math.sqrt(i) end
local elapsed = process.hrtime(start)   -- { seconds, nanoseconds }
print(elapsed[1] * 1000 + elapsed[2] / 1e6 .. ' ms')
```

## uptime {#uptime}

```lua
print(string.format('This program has run for %.1f s.', process.uptime()))
```

## emitWarning {#emitWarning}

```lua
process.emitWarning('The option --old is deprecated; use --new.', 'DeprecationWarning')
```
