<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# color

## Color {#Color}

```ts
import { Color } from 'color';

const orange = new Color(255, 128, 0);
const glass = new Color(200, 230, 255, 0.5);   // alpha 0–1, as in CSS
console.log(orange.toString(), glass.toString());
```

## Color.from {#Color.from}

```ts
import { Color } from 'color';

const sky = Color.from('#87ceeb');
const red = Color.from(0xff0000);
console.log(sky.toString(), red.toString());
```

## Color.r {#Color.r}

```ts
import { Color } from 'color';

const sky = Color.from('#87ceeb');
console.log(sky.r, sky.g, sky.b);   // 135 206 235
```

## Color.g {#Color.g}

```ts
import { Color } from 'color';

const leaf = Color.from(0x4caf50);
if (leaf.g > leaf.r && leaf.g > leaf.b) console.log('mostly green');
```

## Color.b {#Color.b}

```ts
import { Color } from 'color';

const water = Color.from([63, 118, 228]);
console.log(`blue channel: ${water.b}`);
```

## Color.a {#Color.a}

```ts
import { Color } from 'color';

const fog = new Color(220, 220, 220, 0.25);
console.log(fog.a, Color.from('#ffffff').a);   // 0.25 1
```

## Color.equals {#Color.equals}

```ts
import { Color } from 'color';

console.log(Color.from('#ff0000').equals(new Color(255, 0, 0)));   // true
```

## Color.add {#Color.add}

```ts
import { Color } from 'color';

const red = new Color(255, 0, 0, 0.5);
const blue = new Color(0, 0, 255, 0.5);
console.log(red.add(blue).toString());   // mixed by their alpha: #800080 at full alpha
```

## Color.lighten {#Color.lighten}

```ts
import { Color } from 'color';

const button = Color.from('#3366cc');
const hover = button.lighten(0.2);
console.log(hover.toString());
```

## Color.darken {#Color.darken}

```ts
import { Color } from 'color';

const shadow = Color.from('#3366cc').darken(0.4);
console.log(shadow.toString());
```

## Color.withAlpha {#Color.withAlpha}

```ts
import { Color } from 'color';

const overlay = Color.from('#000000').withAlpha(0.5);
console.log(overlay.toString());
```

## Color.toNumber {#Color.toNumber}

```ts
import { Color } from 'color';

console.log(new Color(255, 128, 0).toNumber().toString(16));   // ff8000
```

## Color.toString {#Color.toString}

```ts
import { Color } from 'color';

console.log(`${new Color(255, 128, 0)}`, `${new Color(0, 0, 0, 0.5)}`);   // #ff8000 #00000080
```

## Color.toJSON {#Color.toJSON}

```ts
import { Color } from 'color';

const theme = { background: new Color(17, 17, 17), text: Color.from('#f0f0f0') };
console.log(JSON.stringify(theme));   // colors as their strings
```

## Dye {#Dye}

```ts
import color from 'color';
import redstone from 'redstone';

redstone.setBundledOutput('back', { [color.Dye.LIME]: true, [color.Dye.RED]: false });
```
