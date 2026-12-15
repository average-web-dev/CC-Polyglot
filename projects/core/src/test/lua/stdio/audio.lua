-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- audio, audio/async and audio/dfpwm (20.L L6i): the twin of src/test/ts/stdio/audio.ts in Lua's form, against two
-- fake speakers on the left and right (FakeSpeaker takes one chunk at a time and reports room after 20 / 60 ms, and
-- logs what it is given as `note …`, `sound …`, `audio <samples> <volume>` and `stop`).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local audio = require("audio")
local audioAsync = require("audio/async")
local dfpwm = require("audio/dfpwm")
local async = require("async")
local fs = require("fs")
local peripheral = require("peripheral")
local child_process = require("child_process")

local function log(id) return peripheral.call(id, "log") end
local function audioLines(id)
    local out = {}
    for _, line in ipairs(log(id)) do
        if line:sub(1, 5) == "audio" then out[#out + 1] = line end
    end
    return out
end
local function count(id, wanted)
    local n = 0
    for _, line in ipairs(log(id)) do
        if line == wanted then n = n + 1 end
    end
    return n
end

--- Wait for the next `event` of a source: its arguments.
local function next(source, event)
    return async.await(1, function(callback) source:once(event, function(...) callback(...) end) end)
end

local function sine(samples)
    local pcm = {}
    for i = 1, samples do pcm[i] = math.floor(math.sin((i - 1) * 2 * math.pi / 48) * 100 + 0.5) end
    return pcm
end

-- audio/dfpwm, CC's cc.audio.dfpwm
eq(dfpwm.SAMPLE_RATE, 48000)
do
    local pcm = sine(4096)
    local encoded = dfpwm.encode(pcm)
    eq(type(encoded), "string")
    eq(#encoded, 512, "8 samples per byte")
    local decoded = dfpwm.decode(encoded)
    eq(#decoded, 4096)
    local err = 0
    for i = 2049, 4096 do err = err + math.abs(decoded[i] - pcm[i]) end
    ok(err / 2048 < 40, "mean error " .. err / 2048)

    local encoder = dfpwm.make_encoder()
    local parts = {}
    for start = 1, #pcm, 64 do
        local part = {}
        for i = start, start + 63 do part[#part + 1] = pcm[i] end
        parts[#parts + 1] = encoder(part)
    end
    eq(table.concat(parts), encoded, "a streaming encoder equals one call")

    local decoder = dfpwm.make_decoder()
    local first = decoder(encoded:sub(1, 100))
    local second = decoder(encoded:sub(101))
    eq(#first + #second, 4096)
    eq(first[800], decoded[800], "the decoder keeps its state")
    eq(second[1], decoded[801])
    eq(#dfpwm.encode({ 1, 2, 3 }), 1, "a partial last group is padded")
    eq(dfpwm.encode({}), "")
    eq(#dfpwm.decode(""), 0)
    throws(dfpwm.encode, "ERR_OUT_OF_RANGE", { 200 })
    throws(dfpwm.encode, "ERR_INVALID_ARG_TYPE", "x")
    throws(dfpwm.decode, "ERR_INVALID_ARG_TYPE", {})
end

-- speakers, notes, sounds
eq(audio.speakers(), { "speaker_left", "speaker_right" })
eq(audio.speakers("left"), { "speaker_left" }, "a side")
eq(audio.speakers({ "speaker_right", "right" }), { "speaker_right" }, "once per speaker")
local none, noneErr = audio.speakers("nothing")
eq(none, nil, "no such speaker: nil and the error")
eq(noneErr.code, "ERR_NO_SPEAKER")
eq(noneErr.message, "nothing: No such device")
eq(select(2, audio.speakers("top")).message, "top: Not a speaker")

eq(audio.playNote("harp"), true)
eq(log("speaker_left"), { "note harp 1 12" }, "defaults: volume 1, pitch 12")
eq(log("speaker_right"), { "note harp 1 12" }, "every speaker")
eq(audioAsync.playNote("bass", 2, 6, "right"), true, "audio/async waits in the task")
eq(#log("speaker_left"), 1)
eq(log("speaker_right")[2], "note bass 2 6", "the speakers argument picks the speaker")
eq(audio.playSound("block.note_block.pling"), true)
eq(log("speaker_left")[2], "sound block.note_block.pling 1 1")
eq(audio.playSound("a.busy", nil, nil, { "left", "right" }), false, "a speaker played nothing")
eq(select(2, audio.playNote("harp", 1, 12, "nothing")).code, "ERR_NO_SPEAKER")
throws(audio.playNote, "ERR_INVALID_ARG_TYPE", 1)
throws(audio.playNote, "ERR_INVALID_ARG_TYPE", "harp", "loud")
eq(audio.stop(), true)
eq(log("speaker_left")[#log("speaker_left")], "stop")
eq(log("speaker_right")[#log("speaker_right")], "stop")
local leftLines, rightLines = #log("speaker_left"), #log("speaker_right")
eq(audioAsync.stop("left"), true)
eq({ #log("speaker_left") - leftLines, #log("speaker_right") - rightLines }, { 1, 0 }, "only the left speaker stopped")

-- Sources that cannot be played: nil and the error
fs.writeFileSync("/song.ogg", "OggS" .. ("x"):rep(100))
fs.writeFileSync("/odd.wav", "RIFF\36\0\0\0WAVEfmt \16\0\0\0\1\0\2\0\68\172\0\0\16\177\2\0\4\0\16\0data\0\0\0\0")
do
    local src, err = audio.newSource("/song.ogg")
    eq(src, nil)
    eq(err.code, "ERR_AUDIO_FORMAT")
    ok(err.message:find("Ogg audio is not supported", 1, true), err.message)
    ok(select(2, audio.newSource("/odd.wav")).message:find("this WAV has 2 channel(s), 44100 Hz and 16 bits", 1, true))
    eq(select(2, audio.newSource("/nothing.dfpwm")).code, "ENOENT")
    eq(select(2, audio.newSource({ data = "" })).message, "The audio data is empty")
    throws(audio.newSource, "ERR_INVALID_ARG_VALUE", "ftp://host/x.dfpwm")
    throws(audio.newSource, "ERR_OUT_OF_RANGE", { data = "x" }, { volume = 2 })
end

-- Playing: two chunks (8 KiB of DFPWM, 65536 samples, are one chunk) and a bit.
local sound = dfpwm.encode(sine(65536 * 2 + 4000))
fs.writeFileSync("/music.dfpwm", sound)
do
    local src = assert(audio.newSource("/music.dfpwm", { volume = 0.5 }))
    eq(src:getDuration(), (65536 * 2 + 4000) / 48000)
    eq(src:tell(), 0)
    eq(src:isPlaying(), false)
    local order = {}
    for _, event in ipairs({ "play", "pause", "ended" }) do
        src:on(event, function() order[#order + 1] = event end)
    end
    eq(src:play(), true)
    eq(src:isPlaying(), true, "playing right away")
    next(src, "ended")
    eq(src:isPlaying(), false)
    eq(src:tell(), src:getDuration())
    eq(table.concat(order, ","), "play,ended")
    eq(audioLines("speaker_left"), { "audio 65536 0.5", "audio 65536 0.5", "audio 4000 0.5" })
    eq(audioLines("speaker_right"), audioLines("speaker_left"), "in sync")

    -- Playing again after the end starts over.
    local before = #audioLines("speaker_left")
    assert(src:play())
    next(src, "ended")
    eq(#audioLines("speaker_left") - before, 3)
end

-- Choosing speakers, pausing, seeking, looping, data as the source.
do
    local src = assert(audio.newSource("/music.dfpwm", { speakers = "speaker_right" }))
    eq(src:getSpeakers(), { "speaker_right" })
    local leftBefore = #log("speaker_left")
    local stops = count("speaker_right", "stop")
    assert(src:play())
    next(src, "play")
    ok(audioLines("speaker_right")[#audioLines("speaker_right")]:find("^audio 65536"), "the right speaker plays")
    eq(#log("speaker_left"), leftBefore, "the left one does not")
    src:pause()
    eq(src:isPlaying(), false)
    ok(src:tell() >= 0 and src:tell() < src:getDuration())
    eq(count("speaker_right", "stop"), stops + 1, "pause stops the speaker")

    src:seek(2.5)
    eq(src:tell(), 2.5)
    local n = #audioLines("speaker_right")
    assert(src:play())
    next(src, "play")
    eq(audioLines("speaker_right")[n + 1], "audio " .. (65536 * 2 + 4000 - 120000) .. " 1", "from 2.5 s on")
    src:stop()
    eq(src:tell(), 0, "stop goes back to the start")

    local loop = assert(audio.newSource({ data = sound:sub(1, 8192 + 100) }, { looping = true }))
    eq(loop:isLooping(), true)
    loop:setVolume(0)
    assert(loop:play())
    async.sleep(600)
    eq(loop:isPlaying(), true, "a looping source plays on")
    ok(loop:tell() < loop:getDuration())
    loop:pause()
    local wrapped = 0
    for _, line in ipairs(audioLines("speaker_left")) do
        if line == "audio 800 0" then wrapped = wrapped + 1 end
    end
    ok(wrapped >= 1, "the loop wraps around, at volume 0")
    throws(loop.setVolume, "ERR_OUT_OF_RANGE", loop, -0.1)

    local missing = assert(audio.newSource({ data = sound:sub(1, 100) }, { speakers = "nothing" }))
    local played, err = missing:play()
    eq(played, nil, "no speaker: nil and the error")
    eq(err.code, "ERR_NO_SPEAKER")
    missing:setSpeakers(nil)
    eq(missing:play(), true, "plays once there is a speaker")
    next(missing, "ended")
end

-- A program that plays keeps its job alive until the sound ends; ending it stops the speakers.
fs.writeFileSync("/play.lua", [[
local audio = require("audio")
local src = assert(audio.newSource({ data = require("fs").readFileSync("/music.dfpwm"):sub(1, 8192 * 2) }))
src:on("ended", function() print("ended") end)
src:on("play", function()
    print("started")
    if arg[1] == "exit" then process.exit(4) end
end)
assert(src:play())
]])
do
    local result = child_process.spawnSync("/play.lua", { "wait" }, { stdio = "pipe" })
    eq(result.stdout, "started\nended\n", "the job stays alive until the sound ended; " .. tostring(result.stderr))
    eq(result.status, 0)

    local stops = count("speaker_left", "stop")
    local exited = child_process.spawnSync("/play.lua", { "exit" }, { stdio = "pipe" })
    eq(exited.stdout, "started\n")
    eq(exited.status, 4)
    for _ = 1, 40 do
        if count("speaker_left", "stop") > stops then break end
        async.sleep(50)
    end
    ok(count("speaker_left", "stop") > stops, "process.exit stops the speaker")
end
