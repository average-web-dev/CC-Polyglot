<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# events

## prototype {#prototype}

```ts
import EventEmitter from 'events';

console.log(typeof EventEmitter.prototype.on);   // "function"
```

## defaultMaxListeners {#defaultMaxListeners}

```ts
import EventEmitter from 'events';

EventEmitter.defaultMaxListeners = 50;   // warn only from the 51st listener of one event
```

## once {#once}

```ts
import EventEmitter, { once } from 'events';

const door = new EventEmitter();
setTimeout(() => door.emit('open', 'north'), 1000);
const [side] = await once(door, 'open');
console.log(`The ${side} door opened.`);
```

## on {#on}

```ts
import EventEmitter, { on } from 'events';

const sensor = new EventEmitter();
setInterval(() => sensor.emit('reading', Math.random()), 500);
for await (const [value] of on(sensor, 'reading')) {
    console.log(value);
    if (value > 0.9) break;   // leaving the loop stops listening
}
```

## getEventListeners {#getEventListeners}

```ts
import EventEmitter, { getEventListeners } from 'events';

const bus = new EventEmitter();
bus.on('item', () => {});
console.log(getEventListeners(bus, 'item').length);   // 1
```

## getMaxListeners {#getMaxListeners}

```ts
import EventEmitter, { getMaxListeners } from 'events';

console.log(getMaxListeners(new EventEmitter()));   // 10
```

## setMaxListeners {#setMaxListeners}

```ts
import EventEmitter, { setMaxListeners } from 'events';

const hub = new EventEmitter();
setMaxListeners(100, hub);   // a hub many parts of the program listen to
```

## listenerCount {#listenerCount}

```ts
import EventEmitter, { listenerCount } from 'events';

const bus = new EventEmitter();
bus.on('item', () => {});
console.log(listenerCount(bus, 'item'));   // 1
```

## EventEmitter {#EventEmitter}

```ts
import EventEmitter from 'events';

class Furnace extends EventEmitter {
    smelt(item: string): void {
        this.emit('done', item);
    }
}

const furnace = new Furnace();
furnace.on('done', (item: string) => console.log(`Smelted ${item}.`));
furnace.smelt('iron ore');
```

## EventEmitter.on {#EventEmitter.on}

```ts
import EventEmitter from 'events';

const chest = new EventEmitter();
chest.on('added', (item: string, count: number) => console.log(`+${count} ${item}`));
chest.emit('added', 'coal', 16);
```

## EventEmitter.addListener {#EventEmitter.addListener}

```ts
import EventEmitter from 'events';

const chest = new EventEmitter();
chest.addListener('added', (item: string) => console.log(item));   // the same as on
```

## EventEmitter.prependListener {#EventEmitter.prependListener}

```ts
import EventEmitter from 'events';

const log = new EventEmitter();
log.on('line', (line: string) => console.log(line));
log.prependListener('line', () => process.stdout.write('> '));   // runs first
log.emit('line', 'hello');   // "> hello"
```

## EventEmitter.once {#EventEmitter.once}

```ts
import EventEmitter from 'events';

const miner = new EventEmitter();
miner.once('full', () => console.log('The inventory is full: going home.'));
miner.emit('full');
miner.emit('full');   // no listener any more
```

## EventEmitter.prependOnceListener {#EventEmitter.prependOnceListener}

```ts
import EventEmitter from 'events';

const server = new EventEmitter();
server.on('request', () => console.log('handled'));
server.prependOnceListener('request', () => console.log('first request!'));
server.emit('request');
```

## EventEmitter.off {#EventEmitter.off}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
const show = (item: string) => console.log(item);
bus.on('item', show);
bus.off('item', show);
```

## EventEmitter.removeListener {#EventEmitter.removeListener}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
const show = (item: string) => console.log(item);
bus.on('item', show);
bus.removeListener('item', show);   // the same as off
```

## EventEmitter.removeAllListeners {#EventEmitter.removeAllListeners}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
bus.on('item', () => {});
bus.on('done', () => {});
bus.removeAllListeners('item');   // without a name: every event
```

## EventEmitter.emit {#EventEmitter.emit}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
if (!bus.emit('item', 'coal')) console.log('Nobody listened.');
```

## EventEmitter.listenerCount {#EventEmitter.listenerCount}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
bus.on('error', (e: Error) => console.error(e.message));
console.log(bus.listenerCount('error'));   // 1
```

## EventEmitter.listeners {#EventEmitter.listeners}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
bus.on('item', () => {});
for (const listener of bus.listeners('item')) bus.off('item', listener);
```

## EventEmitter.eventNames {#EventEmitter.eventNames}

```ts
import EventEmitter from 'events';

const bus = new EventEmitter();
bus.on('item', () => {});
bus.on('done', () => {});
console.log(bus.eventNames());   // ['item', 'done']
```

## EventEmitter.setMaxListeners {#EventEmitter.setMaxListeners}

```ts
import EventEmitter from 'events';

const hub = new EventEmitter().setMaxListeners(0);   // 0: no warning, however many
hub.on('tick', () => {});
```

## EventEmitter.getMaxListeners {#EventEmitter.getMaxListeners}

```ts
import EventEmitter from 'events';

console.log(new EventEmitter().getMaxListeners());   // 10
```

## errorMonitor {#errorMonitor}

```ts
import EventEmitter, { errorMonitor } from 'events';

const job = new EventEmitter();
job.on(errorMonitor, (e: Error) => console.error(`logged: ${e.message}`));   // sees it, handles nothing
job.on('error', (e: Error) => console.error(`handled: ${e.message}`));
job.emit('error', new Error('no fuel'));
```

## EmitterLike.on {#EmitterLike.on}

```ts
import { once } from 'events';
import system from 'system';

// Anything with on and off (or removeListener) works with once and on: here the system's event bus.
const [side] = await once(system, 'redstone');
console.log(`Redstone on ${side}`);
```
