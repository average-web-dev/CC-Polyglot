<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio/dfpwm

## SAMPLE_RATE {#SAMPLE_RATE}

```ts
import dfpwm from 'audio/dfpwm';

const seconds = 2;
const tone = new Int8Array(dfpwm.SAMPLE_RATE * seconds).map((_, i) => Math.round(100 * Math.sin((2 * Math.PI * 440 * i) / dfpwm.SAMPLE_RATE)));
console.log(dfpwm.encode(tone).length, 'bytes');
```

## Encoder {#Encoder}

```ts
import dfpwm from 'audio/dfpwm';
import fs from 'fs';

const encoder = new dfpwm.Encoder();   // keeps its state between chunks
const chunk = new Int8Array(dfpwm.SAMPLE_RATE).fill(0);
fs.writeFileSync('/home/silence.dfpwm', encoder.encode(chunk));
```

## Encoder.encode {#Encoder.encode}

```ts
import dfpwm from 'audio/dfpwm';

const encoder = new dfpwm.Encoder();
const parts = [new Int8Array(1000), new Int8Array(1000)].map((samples) => encoder.encode(samples));
console.log(parts.map((p) => p.length));
```

## Encoder.flush {#Encoder.flush}

```ts
import dfpwm from 'audio/dfpwm';

const encoder = new dfpwm.Encoder();
const body = encoder.encode(new Int8Array(1003));
const tail = encoder.flush();   // the last few samples, padded with silence
console.log(body.length + tail.length);
```

## Decoder {#Decoder}

```ts
import dfpwm from 'audio/dfpwm';
import fs from 'fs';

const decoder = new dfpwm.Decoder();
const samples = decoder.decode(fs.readFileSync('/home/music/theme.dfpwm'));
console.log(`${samples.length / dfpwm.SAMPLE_RATE} s of audio`);
```

## Decoder.decode {#Decoder.decode}

```ts
import dfpwm from 'audio/dfpwm';

const decoder = new dfpwm.Decoder();
const first = decoder.decode(new Uint8Array(6000));   // chunk by chunk, as a download arrives
console.log(first.length);   // 8 samples per byte
```

## encode {#encode}

```ts
import dfpwm from 'audio/dfpwm';
import fs from 'fs';

const beep = new Int8Array(dfpwm.SAMPLE_RATE / 2).map((_, i) => (Math.floor(i / 40) % 2 ? 80 : -80));
fs.writeFileSync('/home/beep.dfpwm', dfpwm.encode(beep));
```

## decode {#decode}

```ts
import dfpwm from 'audio/dfpwm';
import fs from 'fs';

const samples = dfpwm.decode(fs.readFileSync('/home/beep.dfpwm'));
const loudest = samples.reduce((max, s) => Math.max(max, Math.abs(s)), 0);
console.log(`peak ${loudest}`);
```

