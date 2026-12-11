<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# turtle

## Introduction {#_intro}

<!-- seed -->
```ts
import turtle from 'turtle';

try {
    turtle.forward();
} catch (e) {
    if ((e as { code?: string }).code !== 'ERR_TURTLE_OBSTRUCTED') throw e;
    turtle.attack();
}
```

```ts
import turtle from 'turtle';

turtle.select(1);                              // a bucket
turtle.use();                                  // fill it from the water in front
turtle.select(2);                              // a block
turtle.use('left', { sneak: true });           // place it against the chest behind the empty space in front
turtle.select(3);                              // a brush, with suspicious sand in front
turtle.use();                                  // brush until it is done
turtle.select(4);                              // empty
turtle.dig(undefined, { force: true });        // break the glass in front by hand, without drops
```

```ts
import system from 'system';

system.on('turtle_tool_broken', (side, item) => console.log(`The ${side} tool (${item}) broke`));
```
