---
module: devices/speaker
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# speaker

A speaker plays notes, the game's sounds and streamed audio. The [`audio`](../audio.md) module plays through all
speakers of the computer at once and is easier to use.

## playNote {#playNote}

Plays a note of a note block instrument at a volume from 0 to 3 (1 by default) and a pitch of 0 to 24 semitones (12 by default). A speaker plays a limited number of notes a tick (8 by default); beyond that nothing is played and it gives false. Fails for an unknown instrument.

## playSound {#playSound}

Plays a sound of the game or of a mod by its id, at a volume from 0 to 3 and a speed from 0.5 to 2 (both 1 by default). One sound plays at a time: false when another one started this tick. Fails for a name that is not valid or names a music disc.

## playAudio {#playAudio}

Streams audio: samples from -128 to 127 (signed bytes or a list of numbers), played at 48 kHz, optionally at a volume. The speaker holds one call's samples at a time (up to 128 × 1024 samples, best given in large parts to avoid stutter); false when it is full, and the bus's `speaker_audio_empty` says when it has room again. The audio is re-encoded (DFPWM), so it is not played exactly.

## stop {#stop}

Stops the streamed audio and the last sound played.
