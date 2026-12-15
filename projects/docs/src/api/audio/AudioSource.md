---
module: audio
class: AudioSource
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# AudioSource

A sound streamed to speakers, in Lua (Lua's form of [`Audio`](Audio.md), after LÖVE's `Source`), made by
[`audio.newSource`](../audio.md#newSource). Playing runs in the background: the sound is read in chunks of about 1.4
seconds, and each chunk goes to every speaker of the play when it has room, so several speakers stay in step. A playing
source keeps the program alive until it ends; when the program ends first, its speakers are stopped.

A source is an event emitter: `"play"` when the first chunk is with the speakers, `"pause"` after `pause` or `stop`,
`"ended"` at the end (not when looping), `"error"` with the error when every speaker was detached.

## AudioSource {#AudioSource}

Made by [`audio.newSource`](../audio.md#newSource), not by calling the class.

## play {#AudioSource.play}

Starts playing, or continues after a pause, in the background: `true`, or `nil` and an `ERR_NO_SPEAKER` error when the
speakers to play on are missing. A source at its end starts over.

## pause {#AudioSource.pause}

Stops playing and keeps the position, so `play` continues from there.

## stop {#AudioSource.stop}

Stops playing and goes back to the start.

## isPlaying {#AudioSource.isPlaying}

Whether the source plays: `play` was called, and it has not paused, stopped or ended since.

## seek {#AudioSource.seek}

Moves to a position in seconds (clamped to the sound); a playing source goes on from there.

## tell {#AudioSource.tell}

The position of the playback in seconds.

## getDuration {#AudioSource.getDuration}

The length of the sound in seconds.

## getVolume {#AudioSource.getVolume}

The volume, from 0 to 1.

## setVolume {#AudioSource.setVolume}

Sets the volume, from 0 to 1 (1 is the speaker's normal volume). It applies from the next chunk, so a second or two
later.

## isLooping {#AudioSource.isLooping}

Whether the source starts over at the end.

## setLooping {#AudioSource.setLooping}

Makes the source start over at the end instead of ending.

## getSpeakers {#AudioSource.getSpeakers}

The speakers that play, as they were named (ids, device paths or sides); an empty list for every speaker.

## setSpeakers {#AudioSource.setSpeakers}

Which speakers play from the next `play` on: one name or a list; `nil` for every speaker.
