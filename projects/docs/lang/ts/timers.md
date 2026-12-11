<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timers

## setTimeout {#setTimeout}

```ts
import timersPromises from 'timers/promises';

setTimeout(() => console.log('Three seconds later.'), 3000);

await timersPromises.setTimeout(1000);   // waits a second
console.log('One second later.');
```

## clearTimeout {#clearTimeout}

```ts
const giveUp = setTimeout(() => {
    console.error('No answer.');
    process.exit(1);
}, 5000);
// … the answer came:
clearTimeout(giveUp);
```

## setInterval {#setInterval}

```ts
import timersPromises from 'timers/promises';

let ticks = 0;
const clock = setInterval(() => {
    if (++ticks === 5) clearInterval(clock);
    console.log(`tick ${ticks}`);
}, 1000);

for await (const _ of timersPromises.setInterval(500)) {
    console.log('half a second');
    break;   // leaving the loop stops the interval
}
```

## clearInterval {#clearInterval}

```ts
const blink = setInterval(() => process.stdout.write('*'), 500);
setTimeout(() => clearInterval(blink), 5000);
```

## setImmediate {#setImmediate}

```ts
setImmediate(() => console.log('after the current code'));
console.log('now');
```

## clearImmediate {#clearImmediate}

```ts
const later = setImmediate(() => console.log('never printed'));
clearImmediate(later);
```

## promises {#promises}

```ts
import timers from 'timers';

await timers.promises.setTimeout(250);
```

## scheduler {#scheduler}

```ts
import { scheduler } from 'timers/promises';

for (let i = 0; i < 1000; i++) {
    // … a long computation …
    if (i % 100 === 0) await scheduler.yield();   // let events and other work in
}
await scheduler.wait(1000);
```

## Timeout.ref {#Timeout.ref}

```ts
const poll = setInterval(() => console.log('polling'), 1000).unref();
// … later, keep the program alive for the polling after all:
poll.ref();
```

## Timeout.unref {#Timeout.unref}

```ts
// A status line every 10 s that does not keep the program alive on its own.
setInterval(() => console.log('still working'), 10_000).unref();
```

## Timeout.hasRef {#Timeout.hasRef}

```ts
const timer = setTimeout(() => {}, 1000);
console.log(timer.hasRef());   // true
```

## Timeout.refresh {#Timeout.refresh}

```ts
// Quit after 30 s without a key press.
const idle = setTimeout(() => process.exit(0), 30_000);
process.stdin.on('keydown', () => idle.refresh());
```

## Timeout.close {#Timeout.close}

```ts
const reminder = setTimeout(() => console.log('Time to refuel!'), 60_000);
reminder.close();   // the same as clearTimeout(reminder)
```

## Immediate.ref {#Immediate.ref}

```ts
setImmediate(() => console.log('runs')).unref().ref();
```

## Immediate.unref {#Immediate.unref}

```ts
setImmediate(() => console.log('runs if the program is still alive')).unref();
```

## Immediate.hasRef {#Immediate.hasRef}

```ts
const next = setImmediate(() => {});
console.log(next.hasRef());   // true
```
