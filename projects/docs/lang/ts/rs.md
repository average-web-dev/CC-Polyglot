<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rs

## getSides {#getSides}

```ts
import rs from 'rs';

for (const side of rs.getSides()) console.log(`${side}: ${rs.getInput(side) ? 'on' : 'off'}`);
```

## setOutput {#setOutput}

```ts
import rs from 'rs';

rs.setOutput('back', true);   // open the door
setTimeout(() => rs.setOutput('back', false), 3000);
```

## getOutput {#getOutput}

```ts
import rs from 'rs';

rs.setOutput('top', !rs.getOutput('top'));   // toggle the lamp
```

## getInput {#getInput}

```ts
import rs from 'rs';
import system from 'system';

system.on('redstone', () => {
    if (rs.getInput('left')) console.log('The pressure plate was stepped on.');
});
```

## setAnalogOutput {#setAnalogOutput}

```ts
import rs from 'rs';

rs.setAnalogOutput('front', 8);   // strength 0–15
```

## setAnalogueOutput {#setAnalogueOutput}

```ts
import rs from 'rs';

rs.setAnalogueOutput('front', 15);
```

## getAnalogOutput {#getAnalogOutput}

```ts
import rs from 'rs';

console.log(`emitting strength ${rs.getAnalogOutput('front')}`);
```

## getAnalogueOutput {#getAnalogueOutput}

```ts
import rs from 'rs';

console.log(rs.getAnalogueOutput('front'));
```

## getAnalogInput {#getAnalogInput}

```ts
import rs from 'rs';

const level = rs.getAnalogInput('back');   // a comparator reading a furnace
console.log(level === 0 ? 'empty' : `filled to ${level} / 15`);
```

## getAnalogueInput {#getAnalogueInput}

```ts
import rs from 'rs';

console.log(rs.getAnalogueInput('back'));
```

## setBundledOutput {#setBundledOutput}

```ts
import rs from 'rs';
import color from 'color';

rs.setBundledOutput('bottom', { [color.Dye.WHITE]: true, [color.Dye.ORANGE]: true });
```

## setAllBundledOutput {#setAllBundledOutput}

```ts
import rs from 'rs';

rs.setAllBundledOutput('bottom', false);
```

## getBundledOutput {#getBundledOutput}

```ts
import rs from 'rs';
import color from 'color';

const states = rs.getBundledOutput('bottom');
rs.setBundledOutput('bottom', { [color.Dye.RED]: !states[color.Dye.RED] });
```

## getBundledInput {#getBundledInput}

```ts
import rs from 'rs';
import color from 'color';

const wires = rs.getBundledInput('bottom');
const names = Object.keys(color.Dye) as (keyof typeof color.Dye)[];
const on = names.filter((name) => wires[color.Dye[name]]);
console.log(`on: ${on.join(', ') || 'none'}`);
```
