<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# redstone

## getSides {#getSides}

```ts
import redstone from 'redstone';

for (const side of redstone.getSides()) console.log(`${side}: ${redstone.getInput(side) ? 'on' : 'off'}`);
```

## setOutput {#setOutput}

```ts
import redstone from 'redstone';

redstone.setOutput('back', true);   // open the door
setTimeout(() => redstone.setOutput('back', false), 3000);
```

## getOutput {#getOutput}

```ts
import redstone from 'redstone';

redstone.setOutput('top', !redstone.getOutput('top'));   // toggle the lamp
```

## getInput {#getInput}

```ts
import redstone from 'redstone';
import system from 'system';

system.on('redstone', () => {
    if (redstone.getInput('left')) console.log('The pressure plate was stepped on.');
});
```

## setAnalogOutput {#setAnalogOutput}

```ts
import redstone from 'redstone';

redstone.setAnalogOutput('front', 8);   // strength 0–15
```

## setAnalogueOutput {#setAnalogueOutput}

```ts
import redstone from 'redstone';

redstone.setAnalogueOutput('front', 15);
```

## getAnalogOutput {#getAnalogOutput}

```ts
import redstone from 'redstone';

console.log(`emitting strength ${redstone.getAnalogOutput('front')}`);
```

## getAnalogueOutput {#getAnalogueOutput}

```ts
import redstone from 'redstone';

console.log(redstone.getAnalogueOutput('front'));
```

## getAnalogInput {#getAnalogInput}

```ts
import redstone from 'redstone';

const level = redstone.getAnalogInput('back');   // a comparator reading a furnace
console.log(level === 0 ? 'empty' : `filled to ${level} / 15`);
```

## getAnalogueInput {#getAnalogueInput}

```ts
import redstone from 'redstone';

console.log(redstone.getAnalogueInput('back'));
```

## setBundledOutput {#setBundledOutput}

```ts
import redstone from 'redstone';
import color from 'color';

redstone.setBundledOutput('bottom', { [color.Dye.WHITE]: true, [color.Dye.ORANGE]: true });
```

## setAllBundledOutput {#setAllBundledOutput}

```ts
import redstone from 'redstone';

redstone.setAllBundledOutput('bottom', false);
```

## getBundledOutput {#getBundledOutput}

```ts
import redstone from 'redstone';
import color from 'color';

const states = redstone.getBundledOutput('bottom');
redstone.setBundledOutput('bottom', { [color.Dye.RED]: !states[color.Dye.RED] });
```

## getBundledInput {#getBundledInput}

```ts
import redstone from 'redstone';
import color from 'color';

const wires = redstone.getBundledInput('bottom');
const names = Object.keys(color.Dye) as (keyof typeof color.Dye)[];
const on = names.filter((name) => wires[color.Dye[name]]);
console.log(`on: ${on.join(', ') || 'none'}`);
```
