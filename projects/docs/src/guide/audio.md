---
title: Playing audio with speakers
description: Play sound files, notes and generated audio through speakers, and process audio with the DFPWM codec.
---

<!--
SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Playing audio with speakers
Speakers play note block notes, Minecraft's sounds and any audio you like. This guide starts with the simple cases,
explains how digital audio works, and then generates and processes audio in a program.

Every example uses all speakers of the computer: the ones on its sides and the ones on a wired network. They all play the
same sound at the same time. An option `speakers` (ids such as `speaker_2`, `/dev` paths or sides) picks some of them.

## Sound files
The global `Audio` works like the one in a web browser. It plays a DFPWM file (the speakers' own format, see
[below](#storing-audio)) or a WAV file with mono 48 kHz PCM:

```ts
let song = new Audio('music/theme.dfpwm');
song.loop = true;
await song.play();
```

`play()` starts the sound and returns once the speakers have the first part of it; the rest is streamed in the
background. A playing `Audio` keeps the program running until the sound ends (or is paused), so this program plays its
song to the end, over and over. `pause()`, `currentTime`, `volume` and the events `'ended'`, `'error'` and
`'timeupdate'` work as in a browser. Instead of a path, `src` can also be a URL, and `new Audio(bytes)` plays a
`Uint8Array` with the contents of a file.

From the shell, the `speaker` program plays a file (`speaker play music/theme.dfpwm`), a note or a sound.

## Notes and sounds
The `audio` module plays the notes of note blocks and Minecraft's own sounds:

```ts
import audio from 'audio';

audio.playNote('harp', { pitch: 12 });
audio.playNote('bell', { pitch: 19, volume: 2 });
audio.playSound('minecraft:entity.creeper.primed');
```

`pitch` counts semitones from 0 to 24, like the clicks on a note block. A speaker plays a limited number of notes per tick (the server
option `max_notes_per_tick`, 8 by default); `playNote` returns `false` when it already has too many.

## A short introduction to digital audio
A sound is a wave: the air pressure goes up and down, many times a second. A microphone turns it into an electrical
signal that does the same. That signal is continuous, so a computer cannot store it as it is. Instead, it measures (or
*samples*) the height of the wave many times a second and rounds every measurement to the nearest value it can store.

This form of sound, a long list of evenly spaced measurements, is called [pulse-code
modulation](https://en.wikipedia.org/wiki/Pulse-code_modulation) (PCM). It is the "standard" form of audio, because it
is so easy to work with: to mix two sounds, for example, you add their samples up.

The speakers play PCM audio too: 48,000 samples a second, each a whole number from -128 to 127 (48 kHz, 8 bit). In a
program, such a sound is an `Int8Array`.

Let's generate a [sine wave](https://en.wikipedia.org/wiki/Sine_wave) of 220 Hz, which sounds like a low hum. One full
wave is 2π long, and we want 220 of them every second, so each of the 48,000 samples a second moves 2π × 220 / 48,000
along the wave. We generate five seconds and hand them to `Audio`; the `audio/dfpwm` module turns them into the
speakers' format first:

```ts
import dfpwm from 'audio/dfpwm';

let samples = new Int8Array(5 * dfpwm.SAMPLE_RATE);
let step = 2 * Math.PI * 220 / dfpwm.SAMPLE_RATE;
for (let i = 0; i < samples.length; i++) {
    samples[i] = Math.round(Math.sin(i * step) * 127);
}

await new Audio(dfpwm.encode(samples)).play();
```

## Storing audio {#storing-audio}
PCM is a good form for working with audio, but a wasteful one for storing it: a WAV file (PCM) is often five times the
size of the same sound as an MP3. Files therefore store audio in compressed formats (*codecs*), which are turned into
PCM to play or process them.

Modern codecs use clever tricks to make the audio as small as possible while keeping it sounding good, but they take
more computing power than a computer in Minecraft has. Speakers use a much simpler one instead: DFPWM (Dynamic Filter
Pulse Width Modulation), the usual audio format of ComputerCraft and OpenComputers, first made popular by the mod
[Computronics](https://github.com/Vexatos/Computronics/). It stores one bit per sample, an eighth of PCM.

The `audio/dfpwm` module converts between DFPWM and PCM: `encode` and `decode` work on a whole sound, and the classes
`Encoder` and `Decoder` work on a stream, one piece after the other, keeping what they need between the pieces.

## Processing audio
Since PCM is just a list of heights, processing it is a loop over the samples. As an example, we add an echo to a
song: every sample gets a quieter copy of the sample from 1.5 seconds earlier (72,000 samples back). The song is
decoded to PCM, processed and encoded again before it is played:

```ts
import fs from 'fs';
import dfpwm from 'audio/dfpwm';

let song = dfpwm.decode(fs.readFileSync('music/theme.dfpwm'));
let delay = 1.5 * dfpwm.SAMPLE_RATE;

let echoed = new Int8Array(song.length);
for (let i = 0; i < song.length; i++) {
    let earlier = i >= delay ? song[i - delay]! : 0;
    // Scale both, so that the sum stays between -128 and 127.
    echoed[i] = Math.round(song[i]! * 0.6 + earlier * 0.4);
}

await new Audio(dfpwm.encode(echoed)).play();
```

A long song is a lot of samples: a three-minute song is over eight million. To keep less in memory at once, read the
file in pieces and process them one at a time with a `Decoder` and an `Encoder`, which carry the codec's state from one
piece to the next.

These examples change the *amplitude* of the wave. Changing its *frequency* (for example, to shift the pitch) is much
more involved: it needs the [fast Fourier transform](https://en.wikipedia.org/wiki/Fast_Fourier_transform) to turn the
amplitudes into frequencies and back.

## The speaker itself
`Audio` and the `audio` module drive the speakers for you. A program can also use one speaker directly, through the
`peripheral` module: its `playAudio(samples)` takes up to 128 × 1024 samples of PCM at a time and returns `false` while
the speaker still has too much to play; the event `speaker_audio_empty` says when it is ready for more.
