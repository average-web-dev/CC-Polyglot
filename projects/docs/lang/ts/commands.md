<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

## spawn {#spawn}

```ts
import commands from 'commands';

const child = commands.spawn('list');
child.stdout.on('data', (text) => console.log(text));
child.on('exit', (code) => console.log(`exit code ${code}`));
```

## exec {#exec}

```ts
import commands from 'commands';

const { stdout, affected } = commands.exec('kill @e[type=minecraft:zombie,distance=..32]');
console.log(stdout, `${affected} zombies removed`);
```

## list {#list}

```ts
import commands from 'commands';

console.log(commands.list().length, 'commands');
console.log(commands.list('gamerule'));   // the arguments after "gamerule"
```

## getDimension {#getDimension}

```ts
import commands from 'commands';

if (commands.getDimension() === 'minecraft:the_nether') console.log('mind the lava');
```

## getBlockPosition {#getBlockPosition}

```ts
import commands from 'commands';

const { x, y, z } = commands.getBlockPosition();
commands.exec(`setblock ${x} ${y + 1} ${z} minecraft:glowstone`);   // a light on top of the computer
```

## getBlockInfos {#getBlockInfos}

```ts
import commands from 'commands';

const { x, y, z } = commands.getBlockPosition();
const blocks = commands.getBlockInfos(x - 2, y - 1, z - 2, x + 2, y - 1, z + 2);   // the 5 × 5 floor
const ores = blocks.filter((block) => block.tags?.has('c:ores'));
console.log(`${ores.length} ores under the computer`);
```

## getBlockInfo {#getBlockInfo}

```ts
import commands from 'commands';

const { x, y, z } = commands.getBlockPosition();
const below = commands.getBlockInfo(x, y - 1, z);
console.log(below.name, below.state);
```

## getEntities {#getEntities}

```ts
import commands from 'commands';

for (const player of commands.getEntities('@a[distance=..16]')) {
    console.log(`${player.displayName ?? player.name}: ${player.health} / ${player.maxHealth}`);
}
```

## CommandProcess.command {#CommandProcess.command}

```ts
import commands from 'commands';

const child = commands.spawn('time query daytime');
child.on('exit', (code) => console.log(`${child.command} ended with ${code}`));
```

## CommandProcess.stdout {#CommandProcess.stdout}

```ts
import commands from 'commands';

let text = '';
const child = commands.spawn('data get entity @p Inventory');
child.stdout.on('data', (chunk) => (text += chunk));
child.stdout.on('end', () => console.log(text.length, 'characters'));
```

## CommandProcess.stderr {#CommandProcess.stderr}

```ts
import commands from 'commands';

const child = commands.spawn('give @p minecraft:not_an_item');
child.stderr.on('data', (message) => console.error(message));
```

## CommandProcess.exitCode {#CommandProcess.exitCode}

```ts
import commands from 'commands';

const child = commands.spawn('weather rain');
child.on('close', () => console.log(child.exitCode === 0 ? 'raining' : 'failed'));
```

## CommandProcess.affected {#CommandProcess.affected}

```ts
import commands from 'commands';

const child = commands.spawn('effect give @a minecraft:speed 30');
child.on('exit', () => console.log(`${child.affected} players got speed`));
```

## CommandProcess.on {#CommandProcess.on}

```ts
import commands from 'commands';

commands.spawn('fill ~-5 ~ ~-5 ~5 ~ ~5 minecraft:air')
    .on('error', (error) => console.error(error.stderr))
    .on('exit', (code) => console.log(`done: ${code}`));
```

## CommandProcess.once {#CommandProcess.once}

```ts
import commands from 'commands';

commands.spawn('save-all').once('exit', () => console.log('world saved'));
```

## CommandProcess.off {#CommandProcess.off}

```ts
import commands from 'commands';

const child = commands.spawn('list');
const show = (code: number) => console.log(code);
child.on('exit', show);
child.off('exit', show);
```

## CommandProcess.emit {#CommandProcess.emit}

```ts
import commands from 'commands';

const child = commands.spawn('list');
child.on('exit', (code) => console.log(`exit ${code}`));
child.emit('exit', 0, null);   // calls the listeners as the real end would
```

## CommandOutputStream.on {#CommandOutputStream.on}

```ts
import commands from 'commands';

commands.spawn('seed').stdout.on('data', (line) => console.log(line));
```

## CommandOutputStream.once {#CommandOutputStream.once}

```ts
import commands from 'commands';

commands.spawn('list').stdout.once('end', () => console.log('no more output'));
```

## CommandOutputStream.off {#CommandOutputStream.off}

```ts
import commands from 'commands';

const out = commands.spawn('list').stdout;
const print = (chunk: string) => console.log(chunk);
out.on('data', print);
out.off('data', print);
```
