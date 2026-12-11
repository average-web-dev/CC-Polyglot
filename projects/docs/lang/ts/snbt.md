<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# snbt

## parse {#parse}

```ts
import * as snbt from 'snbt';

const data = snbt.parse('{Count: 3b, id: "minecraft:torch"}') as { Count: number; id: string };
console.log(`${data.Count} × ${data.id}`);
```

## stringify {#stringify}

```ts
import commands from 'commands';
import * as snbt from 'snbt';

const nbt = snbt.stringify({ CustomName: '"Turtle"', Invulnerable: true });
commands.exec(`summon minecraft:armor_stand ~ ~1 ~ ${nbt}`);
```

## SnbtSyntaxError {#SnbtSyntaxError}

```ts
import * as snbt from 'snbt';

try {
    snbt.parse('{id: "minecraft:stone"');   // no closing brace
} catch (error) {
    if (error instanceof snbt.SnbtSyntaxError) console.error(`bad SNBT at ${error.position}`);
}
```

## SnbtSyntaxError.code {#SnbtSyntaxError.code}

```ts
import * as snbt from 'snbt';

try {
    snbt.parse('[1b, "two"]');   // a list of mixed types
} catch (error) {
    if ((error as { code?: string }).code === 'ERR_SNBT_SYNTAX') console.error('not valid SNBT');
}
```

## SnbtSyntaxError.position {#SnbtSyntaxError.position}

```ts
import * as snbt from 'snbt';

const text = '{a: 1, b: }';
try {
    snbt.parse(text);
} catch (error) {
    if (error instanceof snbt.SnbtSyntaxError) console.error(`${text}\n${' '.repeat(error.position)}^`);
}
```
