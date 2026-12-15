<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio

## speakers {#speakers}

```lua
local audio = require('audio')

local ids, err = audio.speakers()
if ids == nil then print(err.message) return end
print('speakers: ' .. table.concat(ids, ', '))
```

## playNote {#playNote}

```lua
local audio = require('audio')

-- a C major chord on every speaker, in one tick
for _, pitch in ipairs({ 6, 10, 13 }) do audio.playNote('harp', 1, pitch) end
audio.playNote('bell', 0.5, 18, 'left')   -- only the speaker on the left
```

## playSound {#playSound}

```lua
local audio = require('audio')

if not audio.playSound('entity.experience_orb.pickup', 1, 1.5) then
    print('a speaker plays another sound')
end
```

## stop {#stop}

```lua
local audio = require('audio')

audio.stop()             -- every speaker
audio.stop('speaker_1')  -- one of them
```

## newSource {#newSource}

```lua
local audio = require('audio')

local music, err = audio.newSource('/home/music/theme.dfpwm', { volume = 0.5, looping = true })
if music == nil then print(err.message) return end
assert(music:play())
```

## AudioSource {#AudioSource}

```lua
local audio = require('audio')

local music = assert(audio.newSource('https://example.com/song.dfpwm'))
music:on('ended', function() print('done') end)
music:on('error', function(err) print('stopped: ' .. err.message) end)
assert(music:play())
```

## AudioSource.play {#AudioSource.play}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

local ok, err = music:play()
if not ok then print(err.message) end   -- no speaker
```

## AudioSource.pause {#AudioSource.pause}

```lua
local audio = require('audio')
local timer = require('timer')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

assert(music:play())
timer.after(5000, function()
    music:pause()
    print(('paused at %.1f s'):format(music:tell()))
end)
```

## AudioSource.stop {#AudioSource.stop}

```lua
local audio = require('audio')
local timer = require('timer')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

assert(music:play())
timer.after(10000, function() music:stop() end)   -- silent, back at the start
```

## AudioSource.isPlaying {#AudioSource.isPlaying}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

assert(music:play())
print(music:isPlaying())   -- true
```

## AudioSource.seek {#AudioSource.seek}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

music:seek(30)   -- skip the intro
assert(music:play())
```

## AudioSource.tell {#AudioSource.tell}

```lua
local audio = require('audio')
local timer = require('timer')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

assert(music:play())
timer.every(1000, function()
    print(('%.0f / %.0f s'):format(music:tell(), music:getDuration()))
end)
```

## AudioSource.getDuration {#AudioSource.getDuration}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

local seconds = math.floor(music:getDuration())
print(('%d:%02d'):format(math.floor(seconds / 60), seconds % 60))
```

## AudioSource.getVolume {#AudioSource.getVolume}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm', { volume = 0.25 }))

print(music:getVolume())   -- 0.25
```

## AudioSource.setVolume {#AudioSource.setVolume}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

assert(music:play())
music:setVolume(0.3)   -- quieter from the next chunk on
```

## AudioSource.isLooping {#AudioSource.isLooping}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm', { looping = true }))

print(music:isLooping())   -- true
```

## AudioSource.setLooping {#AudioSource.setLooping}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

music:setLooping(true)   -- plays until stopped
assert(music:play())
```

## AudioSource.getSpeakers {#AudioSource.getSpeakers}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm', { speakers = { 'left', 'right' } }))

print(#music:getSpeakers())   -- 2
```

## AudioSource.setSpeakers {#AudioSource.setSpeakers}

```lua
local audio = require('audio')
local music = assert(audio.newSource('/home/music/theme.dfpwm'))

music:setSpeakers('speaker_2')   -- from the next play()
assert(music:play())
```
