---
module: audio
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio

<!-- seed -->
The computer's speakers. `playNote` and `playSound` go to every selected speaker in the same tick (so several
speakers stay in sync) and return whether every speaker played: `false` if one had too many notes this tick or
already plays another sound. They throw if there is no speaker (`code: "ERR_NO_SPEAKER"`), the instrument is unknown
or the sound is a music disc (`code: "ERR_INVALID_ARG_VALUE"`).

## MediaError {#MediaError}

<!-- seed -->


## MediaError.code {#MediaError.code}

<!-- seed -->
`MEDIA_ERR_ABORTED` (1), `MEDIA_ERR_NETWORK` (2), `MEDIA_ERR_DECODE` (3) or `MEDIA_ERR_SRC_NOT_SUPPORTED` (4).

## MediaError.message {#MediaError.message}

<!-- seed -->


## MediaError.MEDIA_ERR_ABORTED {#MediaError.MEDIA_ERR_ABORTED}

<!-- seed -->


## MediaError.MEDIA_ERR_NETWORK {#MediaError.MEDIA_ERR_NETWORK}

<!-- seed -->


## MediaError.MEDIA_ERR_DECODE {#MediaError.MEDIA_ERR_DECODE}

<!-- seed -->


## MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED {#MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED}

<!-- seed -->


## speakers {#speakers}

<!-- seed -->
The ids of the speakers `spec` names (default: all); throws if there is none, or one is no speaker.

## playNote {#playNote}

<!-- seed -->


## playSound {#playSound}

<!-- seed -->


## stop {#stop}

<!-- seed -->
Stop everything the speakers play (also what an `Audio` streams: that one then goes silent).
