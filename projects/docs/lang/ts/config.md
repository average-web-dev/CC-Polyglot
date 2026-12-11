<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# config

## Introduction {#_intro}

```ts
import config from 'config';

const settings = config.define('myprog', {
    speed: { type: 'number', default: 1, min: 0, description: 'How fast.' },
});
settings.get('speed');
settings.set('speed', 2);
```


## ETC {#ETC}

```ts
import config from 'config';

console.log(`settings live in ${config.ETC}`);   // /etc
```

## Config {#Config}

```ts
import config from 'config';

const door = config.define('door', {
    delay: { type: 'number', default: 3, min: 0, description: 'Seconds the door stays open.' },
});
console.log(door instanceof config.Config);   // true
```

## Config.name {#Config.name}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
console.log(door.name);   // door: stored in /etc/door.json
```

## Config.schema {#Config.schema}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3, description: 'Seconds open.' } });
for (const [key, option] of Object.entries(door.schema)) console.log(`${key}: ${option.description}`);
```

## Config.get {#Config.get}

```ts
import config from 'config';
import redstone from 'redstone';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
redstone.setOutput('back', true);
setTimeout(() => redstone.setOutput('back', false), door.get('delay') * 1000);
```

## Config.has {#Config.has}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
console.log(door.has('delay') ? 'set by the user' : 'the default');
```

## Config.set {#Config.set}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3, min: 0 } });
door.set('delay', 5);
```

## Config.unset {#Config.unset}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
door.unset('delay');   // back to 3
```

## Config.keys {#Config.keys}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 }, side: { type: 'string', default: 'back' } });
console.log(door.keys());   // ['delay', 'side']
```

## Config.all {#Config.all}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 }, side: { type: 'string', default: 'back' } });
const { delay, side } = door.all();
console.log(delay, side);
```

## Config.on {#Config.on}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
door.on('change', ({ key, value }) => console.log(`${key} is now ${value}`));
```

## Config.once {#Config.once}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
door.once('change', () => console.log('The first change since the program started.'));
```

## Config.off {#Config.off}

```ts
import config from 'config';

const door = config.define('door', { delay: { type: 'number', default: 3 } });
const show = (change: { key: string }) => console.log(change.key);
door.on('change', show);
door.off('change', show);
```

## ConfigError {#ConfigError}

```ts
import config from 'config';

try {
    config.set('door.delay', 'soon');
} catch (error) {
    if (error instanceof config.ConfigError) console.error(error.message);
}
```

## ConfigError.code {#ConfigError.code}

```ts
import config from 'config';

try {
    config.get('door.colour');
} catch (error) {
    if (error instanceof config.ConfigError && error.code === 'ERR_CONFIG_UNKNOWN') console.error('no such setting');
}
```

## define {#define}

```ts
import config from 'config';

const miner = config.define('miner', {
    depth: { type: 'number', integer: true, min: 1, max: 128, default: 32, description: 'How deep to dig.' },
    torches: { type: 'boolean', default: true },
    ores: { type: 'array', items: 'string', default: ['minecraft:diamond_ore'] },
});
console.log(miner.get('depth'), miner.get('ores'));
```

## getConfig {#getConfig}

```ts
import config from 'config';

const bash = config.getConfig('bash');   // defined by another program, or undefined
console.log(bash?.keys());
```

## names {#names}

```ts
import config from 'config';

console.log(config.names());   // every defined configuration
```

## get {#get}

```ts
import config from 'config';

console.log(config.get('motd.enable'));   // name.key
```

## set {#set}

```ts
import config from 'config';

config.set('motd.enable', false);
```

## unset {#unset}

```ts
import config from 'config';

config.unset('motd.enable');
```

## option {#option}

```ts
import config from 'config';

const delay = config.option('door.delay');
console.log(`${delay.type}, default ${delay.default}: ${delay.description ?? ''}`);
```

## list {#list}

```ts
import config from 'config';

for (const entry of config.list('bash.')) console.log(`${entry.path} = ${JSON.stringify(entry.value)}`);
```

## parse {#parse}

```ts
import config from 'config';

const value = config.parse('motd.enable', 'off');   // false: read as the option's type
config.set('motd.enable', value);
```

## rawGet {#rawGet}

```ts
import config from 'config';

console.log(config.rawGet('miner.depth'));   // what /etc/miner.json holds, defined or not
```

## rawKeys {#rawKeys}

```ts
import config from 'config';

console.log(config.rawKeys('miner'));   // the keys in /etc/miner.json
```

## rawSet {#rawSet}

```ts
import config from 'config';

config.rawSet('miner.depth', 64);   // before the miner has run: checked once it defines the key
```

## rawUnset {#rawUnset}

```ts
import config from 'config';

config.rawUnset('miner.oldOption');   // a key the program no longer defines
```

## on {#on}

```ts
import config from 'config';

config.on('change', ({ path, oldValue, value }) => console.log(`${path}: ${oldValue} → ${value}`));
```

## once {#once}

```ts
import config from 'config';

config.once('change', ({ path }) => console.log(`${path} changed; restart to apply`));
```

## off {#off}

```ts
import config from 'config';

const log = (change: { path: string }) => console.log(change.path);
config.on('change', log);
config.off('change', log);
```

## ConfigOption.type {#ConfigOption.type}

```ts
import config from 'config';

if (config.option('miner.depth').type === 'number') console.log('give a number');
```

## ConfigOption.default {#ConfigOption.default}

```ts
import config from 'config';

console.log(`default: ${config.option('miner.depth').default}`);
```

## ConfigOption.description {#ConfigOption.description}

```ts
import config from 'config';

console.log(config.option('miner.depth').description);
```

## ConfigOption.integer {#ConfigOption.integer}

```ts
import config from 'config';

const levels = config.define('lift', { floor: { type: 'number', integer: true, default: 0 } });
console.log(levels.schema.floor.integer);   // 1.5 is refused
```

## ConfigOption.min {#ConfigOption.min}

```ts
import config from 'config';

config.define('lamp', { brightness: { type: 'number', min: 0, max: 15, default: 15 } });
```

## ConfigOption.max {#ConfigOption.max}

```ts
import config from 'config';

const { max } = config.option('lamp.brightness');
console.log(`at most ${max}`);
```

## ConfigOption.enum {#ConfigOption.enum}

```ts
import config from 'config';

config.define('door', { side: { type: 'string', enum: ['left', 'right', 'back'], default: 'back' } });
```

## ConfigOption.items {#ConfigOption.items}

```ts
import config from 'config';

config.define('sorter', { keep: { type: 'array', items: 'string', default: [] } });   // a list of item ids
```

## ConfigOption.values {#ConfigOption.values}

```ts
import config from 'config';

config.define('sorter', { chests: { type: 'object', values: 'string', default: {} } });   // item id → chest id
```

## ConfigOption.validate {#ConfigOption.validate}

```ts
import config from 'config';

config.define('chat', {
    name: {
        type: 'string', default: 'guest',
        validate: (value) => (/^\w{1,16}$/.test(String(value)) ? undefined : 'letters and digits, at most 16'),
    },
});
```
