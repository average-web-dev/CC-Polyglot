-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The `audio` modules' shared part (20.L L6i): speakers, notes, sounds and the sources of `audio.newSource`, built
--- for a flavour (`audio` blocks, `audio/async` waits in its task). A playing source streams in a task of its own: the
--- track (`internal/audio`, Java's, shared with JS's `Audio`) is read chunk by chunk and each chunk handed to every
--- speaker of the play when it has room (`speaker_audio_empty`), so they stay in sync. A playing source keeps the
--- program alive until it ends; when the program ends first, the speakers are stopped.

local bus = require("internal/events")
local loop = require("internal/loop")
local async = require("internal/async")
local errors = require("internal/errors")
local validators = require("internal/validators")
local events = require("events")
local system = require("system")
local fs = require("fs")
local native = require("internal/audio")
local peripheral = require("peripheral")
local peripheralAsync = require("peripheral/async")
local timers = require("internal/timer")

local M = {}

local SAMPLE_RATE = 48000
--- How long to wait for `speaker_audio_empty` before asking again (the event could be lost when a speaker is detached).
local EMPTY_TIMEOUT_MS = 2000
--- The speaker applies a stop on its next server tick: audio sent sooner would be thrown away with the old.
local STOP_SETTLE_MS = 100
--- How long after the last chunk's end a source counts as ended.
local END_GRACE_MS = 50

local function now() return system.epoch("utc") end

local function noSpeaker(message, level)
    return errors.new("Error", "ERR_NO_SPEAKER", message, level + 1)
end

--- The ids of the speakers `spec` names (an id, a /dev path, a side, or a list of them; default: every speaker), or
--- nil and an `ERR_NO_SPEAKER` error.
function M.speakers(spec)
    local wanted
    if spec == nil then
        wanted = {}
    elseif type(spec) == "string" then
        wanted = { spec }
    else
        validators.validateTable(spec, "speakers")
        wanted = spec
    end
    local ids, seen = {}, {}
    if #wanted == 0 then
        for _, device in ipairs(peripheral.list()) do
            for _, kind in ipairs(device.types) do
                if kind == "speaker" then
                    ids[#ids + 1] = device.id
                    break
                end
            end
        end
        if #ids == 0 then return nil, noSpeaker("No speaker is attached", 2) end
        return ids
    end
    for i, name in ipairs(wanted) do
        validators.validateString(name, "speakers[" .. i .. "]")
        local info = peripheral.get(name)
        if info == nil then return nil, noSpeaker(name .. ": No such device", 2) end
        local speaker = false
        for _, kind in ipairs(info.types) do speaker = speaker or kind == "speaker" end
        if not speaker then return nil, noSpeaker(name .. ": Not a speaker", 2) end
        if not seen[info.id] then
            seen[info.id] = true
            ids[#ids + 1] = info.id
        end
    end
    return ids
end

--- Stop what the speakers play; never fails (a speaker may be gone).
local function stopSpeakers(ids)
    for _, id in ipairs(ids) do pcall(peripheral.call, id, "stop") end
end

-- ── Sources ──────────────────────────────────────────────────────────────────────

local Source = setmetatable({}, { __index = events.EventEmitter })
Source.__index = Source
Source.__name = "AudioSource"
M.Source = Source

--- Emit on the next turn of the loop, never from inside the call that caused it.
function Source:_queue(event, ...)
    local args = table.pack(...)
    loop.immediate(function() self:emit(event, table.unpack(args, 1, args.n)) end)
end

local SCHEME = "^(%a[%w+.-]*):"

--- The bytes of a source: `{ data = bytes }`, an http(s) URL or a path; nil and the error when they cannot be had.
local function bytesOf(src, request)
    if type(src) == "table" then
        validators.validateString(src.data, "src.data")
        return src.data
    end
    validators.validateString(src, "src")
    local scheme = src:match(SCHEME)
    if scheme ~= nil and #scheme > 1 then
        scheme = scheme:lower()
        if scheme ~= "http" and scheme ~= "https" then
            errors.raise(errors.invalidArgValue("src", src, "must be a path or an http(s) URL", 4))
        end
        local body, status = request(src)
        if body == nil then return nil, status end
        if type(status) == "number" and (status < 200 or status > 299) then
            return nil, errors.new("Error", "ERR_HTTP_STATUS", src .. ": HTTP status " .. status, 4, { status = status })
        end
        return body
    end
    local ok, data = pcall(fs.readFileSync, src)
    if not ok then return nil, data end
    return data
end

local function checkVolume(volume, level)
    validators.validateNumber(volume, "volume")
    if not (volume >= 0 and volume <= 1) then
        errors.raise(errors.outOfRange("volume", ">= 0 and <= 1", volume, level + 1))
    end
end

local function speakerSpec(spec)
    if spec == nil then return {} end
    if type(spec) == "string" then return { spec } end
    validators.validateTable(spec, "speakers")
    local list = {}
    for i, name in ipairs(spec) do
        validators.validateString(name, "speakers[" .. i .. "]")
        list[i] = name
    end
    return list
end

--- A source over the sound `src` (`audio.newSource`), or nil and the error.
function M.newSource(src, options, request)
    options = options or {}
    validators.validateTable(options, "options")
    if options.volume ~= nil then checkVolume(options.volume, 3) end
    local bytes, err = bytesOf(src, request)
    if bytes == nil then return nil, err end
    local ok, track = pcall(native.openTrack, bytes)
    if not ok then return nil, track end
    return setmetatable({
        _track = track, _duration = track:getDuration(), _speakers = speakerSpec(options.speakers),
        _volume = options.volume or 1, _looping = options.looping == true, _position = 0, _session = nil,
        _settleUntil = 0,
    }, Source)
end

--- The length in seconds.
function Source:getDuration() return self._duration end

--- Whether the source plays (`play()` was called and it has not paused, stopped or ended since).
function Source:isPlaying() return self._session ~= nil end

--- The volume, 0 to 1.
function Source:getVolume() return self._volume end

--- The speaker's volume, 0 to 1 (1 is normal); it applies from the next chunk, a second or two later.
function Source:setVolume(volume)
    checkVolume(volume, 2)
    self._volume = volume
end

function Source:isLooping() return self._looping end

--- Start over at the end instead of ending.
function Source:setLooping(looping) self._looping = not not looping end

--- The speakers that play (ids, /dev paths or sides); empty: every speaker.
function Source:getSpeakers()
    local copy = {}
    for i, name in ipairs(self._speakers) do copy[i] = name end
    return copy
end

--- Which speakers play from the next `play()` on: an id, a /dev path, a side or a list; nil: every speaker.
function Source:setSpeakers(spec) self._speakers = speakerSpec(spec) end

--- Where the playback is, in seconds.
function Source:tell()
    local session = self._session
    if session == nil or not session.started then return self._position end
    local played = session.fed - math.max(0, session.endsAt - now()) / 1000
    local time = session.startAt + math.max(0, played)
    if self._looping and self._duration > 0 then return time % self._duration end
    return math.min(time, self._duration)
end

function Source:_startSession(ids)
    local session = { speakers = ids, startAt = self._position, fed = 0, endsAt = 0, started = false, waiting = {} }
    self._session = session
    session.task = async.run("audio", function() self:_pump(session) end):detach()
end

function Source:_stopSession()
    local session = self._session
    if session == nil then return end
    self._session = nil
    session.dead = true
    session.task:close()
    stopSpeakers(session.speakers)
    self._settleUntil = now() + STOP_SETTLE_MS
end

--- Start or continue playing (in the background): true, or nil and an `ERR_NO_SPEAKER` error. At the end it starts
--- over.
function Source:play()
    if self._session ~= nil then return true end
    local ids, err = M.speakers(#self._speakers > 0 and self._speakers or nil)
    if ids == nil then return nil, err end
    if self._position >= self._duration then self._position = 0 end
    self:_startSession(ids)
    return true
end

--- Stop playing; the position stays.
function Source:pause()
    if self._session == nil then return end
    self._position = self:tell()
    self:_stopSession()
    self:_queue("pause")
end

--- Stop playing and go back to the start.
function Source:stop()
    self:pause()
    self._position = 0
end

--- Continue from `seconds` (clamped to the sound); a playing source goes on from there.
function Source:seek(seconds)
    validators.validateNumber(seconds, "seconds")
    if seconds ~= seconds or seconds == math.huge or seconds == -math.huge then
        errors.raise(errors.invalidArgValue("seconds", seconds, "must be finite", 2))
    end
    local position = math.max(0, math.min(seconds, self._duration))
    local session = self._session
    if session == nil then
        self._position = position
        return
    end
    local ids = session.speakers
    self:_stopSession()
    self._position = position
    self:_startSession(ids)
end

--- Wait until the speaker reports room again (or a timeout, or the speaker is dropped).
local function waitEmpty(session, id)
    async.await(1, function(callback)
        local timer
        local function done()
            session.waiting[id] = nil
            if timer ~= nil then timer:cancel() end
            callback()
        end
        session.waiting[id] = done
        timer = timers.after(EMPTY_TIMEOUT_MS, done)
        return {
            close = function()
                session.waiting[id] = nil
                timer:cancel()
            end,
        }
    end)
end

local function drop(session, id)
    for i, other in ipairs(session.speakers) do
        if other == id then
            table.remove(session.speakers, i)
            break
        end
    end
    local wake = session.waiting[id]
    if wake ~= nil then wake() end
end

--- Give every speaker the chunk, each when it has room, so that they play the same thing at the same time.
function Source:_feed(session, chunk)
    local volume = self._volume
    for _, id in ipairs({ table.unpack(session.speakers) }) do
        while not session.dead do
            local ok, played = pcall(peripheralAsync.call, id, "playAudio", chunk, volume)
            if not ok then
                if type(played) == "table" and played.code == "ERR_TASK_CLOSED" then error(played, 0) end
                -- The speaker is gone: the others play on.
                drop(session, id)
                break
            end
            if played == true then break end
            waitEmpty(session, id)
        end
    end
    if not session.dead and #session.speakers == 0 then error(noSpeaker("All speakers were detached", 1), 0) end
end

function Source:_pump(session)
    -- If the program ends while this plays, the speakers must not play on.
    local keepAlive = loop.handle(function() stopSpeakers(session.speakers) end)
    local function onEmpty(id)
        local wake = session.waiting[id]
        if wake ~= nil then wake() end
    end
    local function onDetach(device) drop(session, type(device) == "table" and device.id or device) end
    bus.on("speaker_audio_empty", onEmpty)
    bus.on("device_detach", onDetach)
    local track = self._track
    local ok, err = pcall(function()
        local settle = self._settleUntil - now()
        if settle > 0 then async.sleep(settle) end
        track:seek(session.startAt)
        while not session.dead do
            local chunk = track:next()
            if #chunk == 0 then
                if not self._looping or self._duration <= 0 then break end
                track:seek(0)
            else
                self:_feed(session, chunk)
                if session.dead then return end
                local seconds = #chunk / SAMPLE_RATE
                session.fed = session.fed + seconds
                session.endsAt = math.max(session.endsAt, now()) + seconds * 1000
                if not session.started then
                    session.started = true
                    self:_queue("play")
                end
            end
        end
        if session.dead then return end
        -- Everything is with the speakers: wait until it has been played.
        async.sleep(math.max(1, session.endsAt - now() + END_GRACE_MS))
    end)
    bus.off("speaker_audio_empty", onEmpty)
    bus.off("device_detach", onDetach)
    loop.handleClose(keepAlive)
    if session.dead or self._session ~= session then return end
    self._session = nil
    if ok then
        self._position = self._duration
        self:_queue("ended")
    else
        self._position = math.min(session.startAt + session.fed, self._duration)
        stopSpeakers(session.speakers)
        self:_queue("error", err)
    end
end

-- ── Notes and sounds ─────────────────────────────────────────────────────────────

--- The module's functions for a flavour: `call(id, method, …)` calls a speaker, `request(url)` fetches a URL.
function M.flavour(call, request)
    local module = {}

    module.speakers = M.speakers

    local function playOn(spec, method, ...)
        local ids, err = M.speakers(spec)
        if ids == nil then return nil, err end
        local all = true
        for _, id in ipairs(ids) do
            if call(id, method, ...) ~= true then all = false end
        end
        return all
    end

    --- A note of a note block instrument on every speaker (or the ones `speakers` names) in the same tick: whether
    --- every speaker played it, or nil and an `ERR_NO_SPEAKER` error.
    function module.playNote(instrument, volume, pitch, speakers)
        validators.validateString(instrument, "instrument")
        if volume ~= nil then validators.validateNumber(volume, "volume") end
        if pitch ~= nil then validators.validateNumber(pitch, "pitch") end
        return playOn(speakers, "playNote", instrument, volume or 1, pitch or 12)
    end

    --- A Minecraft sound on every speaker (or the ones `speakers` names): whether every speaker played it, or nil and
    --- an `ERR_NO_SPEAKER` error.
    function module.playSound(name, volume, pitch, speakers)
        validators.validateString(name, "name")
        if volume ~= nil then validators.validateNumber(volume, "volume") end
        if pitch ~= nil then validators.validateNumber(pitch, "pitch") end
        return playOn(speakers, "playSound", name, volume or 1, pitch or 1)
    end

    --- Stop everything the speakers play (a playing source then goes silent): true, or nil and an error.
    function module.stop(speakers)
        local ids, err = M.speakers(speakers)
        if ids == nil then return nil, err end
        for _, id in ipairs(ids) do call(id, "stop") end
        return true
    end

    --- A source over a sound (`love.audio.newSource`): `src` a path, an http(s) URL or `{ data = bytes }` (DFPWM or mono
    --- 48 kHz PCM WAV); nil and the error when it cannot be read or is no supported format (`ERR_AUDIO_FORMAT`).
    --- `options`: `speakers`, `volume` (0 to 1), `looping`.
    function module.newSource(src, options) return M.newSource(src, options, request) end

    return module
end

return M
