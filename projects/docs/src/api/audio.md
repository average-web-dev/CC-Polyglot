---
module: audio
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio

The computer's speakers: notes, the game's sounds, and sounds played from files or bytes ([`Audio`](audio/Audio.md),
also a global value, as in a browser). The module comes in a blocking and a promise flavour (`audio/promises`); its
codec is `audio/dfpwm`. In Lua the sounds are [sources](audio/AudioSource.md) made by `newSource`, after LÖVE's
`love.audio`, the options are arguments as on CC's speaker, and the flavour that waits in a task is `audio/async`.

A call goes to every speaker of the computer, or to the speakers it names (by id, path in `/dev` or side). Notes and
sounds reach all of them in the same tick, so several speakers stay in step. Playing gives whether every speaker
played: false when one had too many notes this tick or already plays another sound. It fails with `ERR_NO_SPEAKER`
when there is no speaker, and with `ERR_INVALID_ARG_VALUE` for an unknown instrument or a music disc.

## MediaError {#MediaError}

Why an `Audio` could not play, as in a browser: its code and a message.

## MediaError.code {#MediaError.code}

The kind of error: aborted (1), network (2), decoding (3) or a source that is not supported (4).

## MediaError.message {#MediaError.message}

What went wrong, in words.

## MediaError.MEDIA_ERR_ABORTED {#MediaError.MEDIA_ERR_ABORTED}

The code of an aborted load: 1.

## MediaError.MEDIA_ERR_NETWORK {#MediaError.MEDIA_ERR_NETWORK}

The code of a failed download: 2.

## MediaError.MEDIA_ERR_DECODE {#MediaError.MEDIA_ERR_DECODE}

The code of data that could not be decoded: 3.

## MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED {#MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED}

The code of a source that is not supported (not DFPWM or WAV, no speaker): 4.

## speakers {#speakers}

The ids of the speakers named (by default all of them). Fails when there is none, or a device named is no speaker.

## playNote {#playNote}

Plays a note of a note block instrument (harp, bass drum, snare, hat, bass, flute, bell, guitar, chime, xylophone,
iron xylophone, cow bell, didgeridoo, bit, banjo, pling) at a pitch of 0 to 24 semitones (12 by default; 0, 12 and 24
are F♯) and a volume of 0 to 3 (1 by default). A speaker plays a limited number of notes a tick (a server setting,
8 by default).

## playSound {#playSound}

Plays a sound of the game by its id, at a volume of 0 to 3 and a pitch of 0.5 to 2 (both 1 by default). A speaker
plays one sound at a time; music discs are refused.

## stop {#stop}

Stops everything the speakers play, also what an `Audio` streams (which then goes silent).

## AudioInit {#AudioInit}

How a new audio player plays.

- `speakers` (string or list of strings, optional): the speakers that play, by id, device path or side; every speaker of
  the computer if not given.

## PlayNoteOptions {#PlayNoteOptions}

How a note is played.

- `pitch` (number, optional): the pitch in semitones, from 0 to 24 (0, 12 and 24 are F♯); 12 if not given.
- `volume` (number, optional): from 0 to 3; 1 if not given.
- `speakers` (string or list of strings, optional): the speakers that play, by id, device path or side; every speaker of
  the computer if not given.

## PlaySoundOptions {#PlaySoundOptions}

How a sound is played.

- `volume` (number, optional): from 0 to 3; 1 if not given.
- `pitch` (number, optional): the speed the sound is played at, from 0.5 to 2; 1 if not given.
- `speakers` (string or list of strings, optional): the speakers that play, by id, device path or side; every speaker of
  the computer if not given.

## AudioTargetOptions {#AudioTargetOptions}

The speakers an operation goes to.

- `speakers` (string or list of strings, optional): the speakers that play, by id, device path or side; every speaker of
  the computer if not given.

## newSource {#newSource}

A [source](audio/AudioSource.md) over a sound, in Lua (Lua's form of the `Audio` constructor): from a file, an http(s)
URL or bytes (`{ data = bytes }`), in DFPWM or as mono 48 kHz PCM WAV, read the same way as `Audio` reads it. It gives
`nil` and the error when the sound cannot be had (a missing file, a download that failed) or is no format the speakers
play (`ERR_AUDIO_FORMAT`, with what to convert it to).

## AudioSourceOptions {#AudioSourceOptions}

How a new source plays.

- `speakers` (string or list of strings, optional): the speakers that play, by id, device path or side; every speaker of
  the computer if not given.
- `volume` (number, optional): from 0 to 1; 1 if not given.
- `looping` (boolean, optional): start over at the end instead of ending; false if not given.
