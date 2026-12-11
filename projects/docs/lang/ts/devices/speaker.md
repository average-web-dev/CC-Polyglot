<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# speaker

## playNote {#playNote}

```ts
import peripheral from 'peripheral';

const [speaker] = peripheral.find('speaker');
for (const pitch of [6, 10, 13, 18]) speaker.playNote('harp', 1, pitch);
```

## playSound {#playSound}

```ts
import peripheral from 'peripheral';

const [speaker] = peripheral.find('speaker');
speaker.playSound('minecraft:entity.experience_orb.pickup');
```

## playAudio {#playAudio}

```ts
import peripheral from 'peripheral';

const [speaker] = peripheral.find('speaker');
const beep = new Int8Array(48_000).map((_, i) => (Math.floor(i / 50) % 2 === 0 ? 100 : -100));   // a square wave
speaker.playAudio(beep);
```

## stop {#stop}

```ts
import peripheral from 'peripheral';

const [speaker] = peripheral.find('speaker');
speaker.stop();
```
