---
module: audio
class: Audio
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Audio

A sound played through the computer's speakers, as an audio element in a browser plays it: from a file, a URL or bytes,
in DFPWM or WAV. It is a global value. Every speaker of a play gets the same audio at the same time; the sound is fed
to them as they ask for more. A playing sound keeps the program alive until it ends or is paused, and the speakers stop
when the program ends.

What happens is told by events, as in a browser: loading (`loadstart`, `durationchange`, `loadedmetadata`,
`loadeddata`, `canplay`, `canplaythrough`), playing (`play`, `playing`, `pause`, `ended`), the position (`timeupdate`,
four times a second while playing; `seeking`, `seeked`), the volume (`volumechange`) and errors (`error`).

## Audio {#Audio}

Makes a sound, optionally from a path or URL right away.

## src {#Audio.src}

The path or URL of the sound. A relative path is taken from the working directory when it is set; an http or https
URL is downloaded. Empty when the sound is given as bytes.

## currentSrc {#Audio.currentSrc}

The source in use: the same as `src`.

## srcObject {#Audio.srcObject}

The sound as bytes (DFPWM or WAV data) instead of a path or URL.

## speakers {#Audio.speakers}

The speakers that play it (ids, paths in `/dev` or sides); empty means every speaker. A change applies from the next
play.

## error {#Audio.error}

Why the sound could not play, as a [media error](../audio.md#MediaError), or nothing.

## readyState {#Audio.readyState}

How far the sound is loaded: 0 until it is loaded, then 4.

## paused {#Audio.paused}

Whether the sound is paused (also before it was ever played, and after it ended).

## ended {#Audio.ended}

Whether the sound played to its end.

## seeking {#Audio.seeking}

Whether the position is being changed: always false, as a change applies at once.

## duration {#Audio.duration}

The length in seconds; not a number until the sound is loaded.

## currentTime {#Audio.currentTime}

The position in seconds. Changing it while the sound plays continues from there.

## loop {#Audio.loop}

Whether the sound starts over at its end.

## muted {#Audio.muted}

Whether the sound is silent; it keeps playing.

## volume {#Audio.volume}

The volume, from 0 to 1 (1 is the speaker's normal volume). A change is heard a second or two later, with the next
part fed to the speakers. Fails with `IndexSizeError` outside that range.

## playbackRate {#Audio.playbackRate}

The speed: always 1.

## defaultPlaybackRate {#Audio.defaultPlaybackRate}

The default speed: always 1.

## play {#Audio.play}

Starts or continues playing; a sound that ended starts over. Gives a promise that is fulfilled once the speakers have
the first audio, and rejected with `NotSupportedError` (no source, one that cannot be read, no speaker) or `AbortError`
(paused or given another source first).

## pause {#Audio.pause}

Stops playing; the position stays.

## load {#Audio.load}

Loads the source again: playing stops and the position goes back to the start.

## onplay {#Audio.onplay}

The function called for `play`: playing was asked for.

## onplaying {#Audio.onplaying}

The function called for `playing`: the speakers have the first audio.

## onpause {#Audio.onpause}

The function called for `pause`.

## onended {#Audio.onended}

The function called for `ended`: the sound played to its end.

## onerror {#Audio.onerror}

The function called for `error`.

## ontimeupdate {#Audio.ontimeupdate}

The function called for `timeupdate`: the position changed.

## onvolumechange {#Audio.onvolumechange}

The function called for `volumechange`: the volume or muting changed.

## onloadstart {#Audio.onloadstart}

The function called for `loadstart`: loading began.

## ondurationchange {#Audio.ondurationchange}

The function called for `durationchange`: the length is known.

## onloadedmetadata {#Audio.onloadedmetadata}

The function called for `loadedmetadata`.

## onloadeddata {#Audio.onloadeddata}

The function called for `loadeddata`.

## oncanplay {#Audio.oncanplay}

The function called for `canplay`.

## oncanplaythrough {#Audio.oncanplaythrough}

The function called for `canplaythrough`: the whole sound is loaded.

## onseeking {#Audio.onseeking}

The function called for `seeking`: the position is being changed.

## onseeked {#Audio.onseeked}

The function called for `seeked`: the position was changed.

## HAVE_NOTHING {#Audio.HAVE_NOTHING}

The ready state of a sound not loaded yet: 0.

## HAVE_METADATA {#Audio.HAVE_METADATA}

The ready state once the length is known: 1.

## HAVE_CURRENT_DATA {#Audio.HAVE_CURRENT_DATA}

The ready state once the current position can play: 2.

## HAVE_FUTURE_DATA {#Audio.HAVE_FUTURE_DATA}

The ready state once more than the current position can play: 3.

## HAVE_ENOUGH_DATA {#Audio.HAVE_ENOUGH_DATA}

The ready state of a sound that is loaded: 4.

## addEventListener {#Audio.addEventListener}

Calls a function for every event of a type, as for any event target.
