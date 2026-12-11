<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# console

## Console {#Console}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);

file.log('started at', new Date().toISOString());   // goes to /var/log/miner.log
```

## Console.log {#Console.log}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.log('dug', 12, 'blocks');
```

## Console.info {#Console.info}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.info('fuel level', 812);
```

## Console.debug {#Console.debug}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.debug('position', { x: 3, y: 40, z: -7 });
```

## Console.dirxml {#Console.dirxml}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.dirxml({ ore: 'minecraft:iron_ore' });   // as log()
```

## Console.warn {#Console.warn}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.warn('fuel below 100');   // to the console's stderr
```

## Console.error {#Console.error}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.error(new Error('blocked by bedrock'));
```

## Console.dir {#Console.dir}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.dir({ inventory: [{ name: 'minecraft:coal', count: 12 }] }, { depth: 4 });
```

## Console.trace {#Console.trace}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.trace('how did we get here?');   // with the stack
```

## Console.assert {#Console.assert}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
const fuel = 40;
file.assert(fuel > 100, 'not enough fuel:', fuel);   // writes only when the value is falsy
```

## Console.clear {#Console.clear}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.clear();   // clears only when the stream is a TTY
```

## Console.count {#Console.count}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
for (const ore of ['coal', 'iron', 'coal']) file.count(ore);   // coal: 1, iron: 1, coal: 2
```

## Console.countReset {#Console.countReset}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.count('trips');
file.countReset('trips');
```

## Console.group {#Console.group}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.group('Layer 12');
file.log('3 coal');
file.groupEnd();
```

## Console.groupCollapsed {#Console.groupCollapsed}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.groupCollapsed('details');   // as group()
file.log('slot 0: torch');
file.groupEnd();
```

## Console.groupEnd {#Console.groupEnd}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.group('chest 1');
file.log('64 cobblestone');
file.groupEnd();
file.log('back at the top level');
```

## Console.time {#Console.time}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.time('layer');
// … dig a layer …
file.timeEnd('layer');
```

## Console.timeEnd {#Console.timeEnd}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.time('sort');
[5, 3, 9].sort();
file.timeEnd('sort');   // sort: 0.12ms
```

## Console.timeLog {#Console.timeLog}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.time('trip');
file.timeLog('trip', 'reached the mine');
file.timeEnd('trip');
```

## Console.table {#Console.table}

```ts
import { Console } from 'console';
import fs from 'fs';

const toFile = { write: (text: string | Uint8Array) => (fs.appendFileSync('/var/log/miner.log', text), true) };
const file = new Console(toFile);
file.table([{ ore: 'coal', count: 31 }, { ore: 'iron', count: 9 }]);
```

## log {#log}

```ts
console.log('Hello,', 'world', 42, { ok: true });
```

## info {#info}

```ts
console.info('connected to', 'lab-door');
```

## debug {#debug}

```ts
console.debug('state', { step: 3 });
```

## dirxml {#dirxml}

```ts
console.dirxml({ a: 1 });   // as console.log
```

## warn {#warn}

```ts
console.warn('low fuel');   // to stderr
```

## error {#error}

```ts
try {
    JSON.parse('{');
} catch (error) {
    console.error('bad settings file:', error);
}
```

## dir {#dir}

```ts
console.dir(process.env, { depth: 0 });
```

## trace {#trace}

```ts
function step(): void {
    console.trace('step called');
}
step();
```

## assert {#assert}

```ts
const slot = 3;
console.assert(slot >= 0 && slot < 16, 'slot out of range:', slot);
```

## clear {#clear}

```ts
console.clear();
console.log('Fresh screen');
```

## count {#count}

```ts
process.stdin.on('data', () => console.count('lines'));
```

## countReset {#countReset}

```ts
console.count();
console.countReset();   // the 'default' counter
```

## group {#group}

```ts
console.group('Inventory');
console.log('12 coal');
console.log('3 iron');
console.groupEnd();
```

## groupCollapsed {#groupCollapsed}

```ts
console.groupCollapsed('Details');
console.log('more indented');
console.groupEnd();
```

## groupEnd {#groupEnd}

```ts
console.group('outer');
console.group('inner');
console.groupEnd();
console.groupEnd();
```

## time {#time}

```ts
console.time('download');
const response = await fetch('https://example.com/');
await response.text();
console.timeEnd('download');
```

## timeEnd {#timeEnd}

```ts
console.time('loop');
for (let i = 0; i < 100_000; i++);
console.timeEnd('loop');
```

## timeLog {#timeLog}

```ts
console.time('build');
console.timeLog('build', 'walls done');
console.timeEnd('build');
```

## table {#table}

```ts
console.table({ coal: 31, iron: 9, gold: 2 });
console.table([{ name: 'turtle-1', fuel: 812 }, { name: 'turtle-2', fuel: 90 }], ['name']);
```

