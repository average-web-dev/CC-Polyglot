<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# redstone_relay

## setOutput {#setOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
relay.setOutput('top', true);   // the lamp on top of the relay
```

## getOutput {#getOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
relay.setOutput('top', !relay.getOutput('top'));   // toggle
```

## getInput {#getInput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
if (relay.getInput('front')) console.log('The button was pressed.');
```

## setAnalogOutput {#setAnalogOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
relay.setAnalogOutput('back', 7);   // strength 0–15
```

## setAnalogueOutput {#setAnalogueOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
relay.setAnalogueOutput('back', 15);
```

## getAnalogOutput {#getAnalogOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
console.log(relay.getAnalogOutput('back'));
```

## getAnalogueOutput {#getAnalogueOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
console.log(relay.getAnalogueOutput('back'));
```

## getAnalogInput {#getAnalogInput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
const fill = relay.getAnalogInput('left');   // a comparator reading a chest
console.log(`The chest is about ${Math.round((fill / 15) * 100)} % full.`);
```

## getAnalogueInput {#getAnalogueInput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
console.log(relay.getAnalogueInput('left'));
```

## setBundledOutput {#setBundledOutput}

```ts
import peripheral from 'peripheral';
import color from 'color';

const [relay] = peripheral.find('redstone_relay');
relay.setBundledOutput('bottom', { [color.Dye.RED]: true, [color.Dye.BLUE]: false });
```

## setAllBundledOutput {#setAllBundledOutput}

```ts
import peripheral from 'peripheral';

const [relay] = peripheral.find('redstone_relay');
relay.setAllBundledOutput('bottom', false);   // every wire off
```

## getBundledOutput {#getBundledOutput}

```ts
import peripheral from 'peripheral';
import color from 'color';

const [relay] = peripheral.find('redstone_relay');
console.log(relay.getBundledOutput('bottom')[color.Dye.RED]);
```

## getBundledInput {#getBundledInput}

```ts
import peripheral from 'peripheral';
import color from 'color';

const [relay] = peripheral.find('redstone_relay');
if (relay.getBundledInput('bottom')[color.Dye.GREEN]) console.log('The green wire is on.');
```
