---
module: audio
class: Audio
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Audio

<!-- seed -->
A sound played through the computer's speakers. All speakers of a play get the same audio at the same time. A playing
`Audio` keeps the program alive until it ends or is paused; when the program ends the speakers are stopped.

## Audio {#Audio}

<!-- seed -->
The global `Audio`.

## src {#Audio.src}

<!-- seed -->
The path or URL; a relative path is resolved against the working directory when it is set. `""` for `srcObject`.

## currentSrc {#Audio.currentSrc}

<!-- seed -->


## srcObject {#Audio.srcObject}

<!-- seed -->
The sound as bytes (DFPWM or WAV data) instead of a `src`.

## speakers {#Audio.speakers}

<!-- seed -->
The speakers that play (ids); empty: every speaker. Takes effect with the next `play()`.

## error {#Audio.error}

<!-- seed -->


## readyState {#Audio.readyState}

<!-- seed -->
0 until the source is loaded, then 4.

## paused {#Audio.paused}

<!-- seed -->


## ended {#Audio.ended}

<!-- seed -->


## seeking {#Audio.seeking}

<!-- seed -->


## duration {#Audio.duration}

<!-- seed -->
Seconds; `NaN` until the source is loaded.

## currentTime {#Audio.currentTime}

<!-- seed -->
Seconds. Setting it while playing continues from there.

## loop {#Audio.loop}

<!-- seed -->


## muted {#Audio.muted}

<!-- seed -->


## volume {#Audio.volume}

<!-- seed -->
0 to 1: the speaker's volume (1 is normal). Applies to the next chunk, a second or two later.

## playbackRate {#Audio.playbackRate}

<!-- seed -->


## defaultPlaybackRate {#Audio.defaultPlaybackRate}

<!-- seed -->


## play {#Audio.play}

<!-- seed -->
Start or continue playing. Resolves once the speakers have the first audio; rejects with `NotSupportedError` (no
source, a bad one, no speaker) or `AbortError` (`pause()` or a new source came first). At the end of the sound
it starts over.

## pause {#Audio.pause}

<!-- seed -->
Stop playing; `currentTime` stays.

## load {#Audio.load}

<!-- seed -->
Load the source again (stops playing, goes back to the start).

## onplay {#Audio.onplay}

<!-- seed -->


## onplaying {#Audio.onplaying}

<!-- seed -->


## onpause {#Audio.onpause}

<!-- seed -->


## onended {#Audio.onended}

<!-- seed -->


## onerror {#Audio.onerror}

<!-- seed -->


## ontimeupdate {#Audio.ontimeupdate}

<!-- seed -->


## onvolumechange {#Audio.onvolumechange}

<!-- seed -->


## onloadstart {#Audio.onloadstart}

<!-- seed -->


## ondurationchange {#Audio.ondurationchange}

<!-- seed -->


## onloadedmetadata {#Audio.onloadedmetadata}

<!-- seed -->


## onloadeddata {#Audio.onloadeddata}

<!-- seed -->


## oncanplay {#Audio.oncanplay}

<!-- seed -->


## oncanplaythrough {#Audio.oncanplaythrough}

<!-- seed -->


## onseeking {#Audio.onseeking}

<!-- seed -->


## onseeked {#Audio.onseeked}

<!-- seed -->


## HAVE_NOTHING {#Audio.HAVE_NOTHING}

<!-- seed -->


## HAVE_METADATA {#Audio.HAVE_METADATA}

<!-- seed -->


## HAVE_CURRENT_DATA {#Audio.HAVE_CURRENT_DATA}

<!-- seed -->


## HAVE_FUTURE_DATA {#Audio.HAVE_FUTURE_DATA}

<!-- seed -->


## HAVE_ENOUGH_DATA {#Audio.HAVE_ENOUGH_DATA}

<!-- seed -->


## addEventListener {#Audio.addEventListener}

<!-- seed -->

