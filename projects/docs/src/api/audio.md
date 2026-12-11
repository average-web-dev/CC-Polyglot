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
codec is `audio/dfpwm`.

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

<!-- seed -->
Options of `new Audio(src, options)`.

- `speakers` (`string | readonly string[]`, optional): Which speakers play (ids, /dev paths or sides); default: every speaker of the computer.

## PlayNoteOptions {#PlayNoteOptions}

<!-- seed -->
- `pitch` (number, optional): In semitones, 0 to 24 (0, 12 and 24 are F#). Default 12.
- `volume` (number, optional): 0 to 3, default 1.
- `speakers` (`string | readonly string[]`, optional): Speaker ids, /dev paths or sides; default: every speaker of the computer.

## PlaySoundOptions {#PlaySoundOptions}

<!-- seed -->
- `volume` (number, optional): 0 to 3, default 1.
- `pitch` (number, optional): 0.5 to 2, default 1.
- `speakers` (`string | readonly string[]`, optional): Speaker ids, /dev paths or sides; default: every speaker of the computer.

## AudioTargetOptions {#AudioTargetOptions}

<!-- seed -->
Which speakers a call goes to.

- `speakers` (`string | readonly string[]`, optional): Speaker ids, /dev paths or sides; default: every speaker of the computer.
