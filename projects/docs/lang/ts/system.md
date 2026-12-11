<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# system

## Signal {#Signal}

```ts
import system from 'system';

process.kill(42, system.Signal.SIGTERM);   // the same as process.kill(42, 'SIGTERM')
```

## gameDate {#gameDate}

```ts
import system from 'system';

const now = system.gameDate();
console.log(now.toISOString().slice(11, 16));   // "18:30"
console.log(`day ${system.day()}, ${now.getUTCHours()}:${String(now.getUTCMinutes()).padStart(2, '0')}`);
```

## on {#on}

```ts
import system from 'system';

system.on('redstone', () => console.log('A redstone input changed.'));
system.on('processEnd', (info, code) => console.log(`Process ${info.pid} ended with ${code}.`));
```

## processes {#processes}

```ts
import system from 'system';

for (const info of system.processes()) {
    console.log(`${String(info.pid).padStart(4)} ${info.state.padEnd(8)} ${info.argv.slice(1).join(' ')}`);
}
```

## process {#process}

```ts
import system from 'system';
import fs from 'fs';

const pid = Number(fs.readFileSync('/var/run/miner.pid', 'utf8'));
if (system.process(pid) === undefined) console.log('The miner is not running.');
```

## once {#once}

```ts
import system from 'system';

system.once('disk', (side) => console.log(`A disk was inserted on the ${side}.`));
```

## off {#off}

```ts
import system from 'system';

const onRedstone = (side: string) => console.log(`Redstone changed on ${side}`);
system.on('redstone', onRedstone);
setTimeout(() => system.off('redstone', onRedstone), 60_000);   // listen for a minute
```

## listenerCount {#listenerCount}

```ts
import system from 'system';

console.log(system.listenerCount('redstone'));
```

## emit {#emit}

```ts
import system from 'system';

// Another program listens with system.on('door', (state) => …).
system.emit('door', { open: true, by: 'Steve' });
```

## startTimer {#startTimer}

```ts
import system from 'system';

const id = system.startTimer(2.5);
system.on('timer', (fired) => {
    if (fired === id) console.log('Two and a half seconds are over.');
});
```

## cancelTimer {#cancelTimer}

```ts
import system from 'system';

const id = system.startTimer(10);
system.cancelTimer(id);
```

## setAlarm {#setAlarm}

```ts
import system from 'system';

const dawn = system.setAlarm(6);   // 06:00 in the world
system.on('alarm', (id) => {
    if (id === dawn) console.log('Good morning!');
});
```

## cancelAlarm {#cancelAlarm}

```ts
import system from 'system';

const alarm = system.setAlarm(18.5);
system.cancelAlarm(alarm);
```

## shutdown {#shutdown}

```ts
import system from 'system';

console.log('Nothing left to do: turning off.');
system.shutdown();
```

## reboot {#reboot}

```ts
import system from 'system';
import fs from 'fs';

fs.writeFileSync('/boot.js', 'console.log("new boot file");\n');
system.reboot();
```

## getHost {#getHost}

```ts
import system from 'system';

console.log(system.getHost());   // the mod's name and version, and Minecraft's
```

## getComputerID {#getComputerID}

```ts
import system from 'system';

console.log(`This is computer #${system.getComputerID()}.`);
```

## computerID {#computerID}

```ts
import system from 'system';

const name = `turtle-${system.computerID()}`;
console.log(name);
```

## getComputerLabel {#getComputerLabel}

```ts
import system from 'system';

console.log(system.getComputerLabel() ?? 'This computer has no label.');
```

## computerLabel {#computerLabel}

```ts
import system from 'system';

const label = system.computerLabel() ?? `computer-${system.computerID()}`;
console.log(label);
```

## setComputerLabel {#setComputerLabel}

```ts
import system from 'system';

system.setComputerLabel('Miner 1');   // keeps the files when the turtle is picked up
```

## clock {#clock}

```ts
import system from 'system';

const start = system.clock();
// … some work …
console.log(`took ${(system.clock() - start).toFixed(2)} s`);
```

## time {#time}

```ts
import system from 'system';

const hour = system.time();
console.log(hour >= 6 && hour < 18 ? 'Day' : 'Night');
console.log(`Real time (UTC): ${system.time('utc').toFixed(2)}`);
```

## day {#day}

```ts
import system from 'system';

console.log(`Day ${system.day()} of the world`);
```

## epoch {#epoch}

```ts
import system from 'system';

const start = system.epoch('utc');
// … some work …
console.log(`${system.epoch('utc') - start} ms of real time`);
```

## sleep {#sleep}

```ts
import system from 'system';
import systemPromises from 'system/promises';

system.sleep(20);                  // one second (20 ticks); blocks the program
await systemPromises.sleep(10);    // half a second; other work of the program goes on
```

## yield {#yield}

```ts
import system from 'system';

for (let i = 0; i < 10_000; i++) {
    // … heavy work …
    if (i % 1000 === 0) system.yield();   // let other programs run
}
```
