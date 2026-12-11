<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# image

## parseNfp {#parseNfp}

```ts
import image from 'image';
import { Term } from 'term';

const smiley = image.parseNfp('4444\n4f4f\n4444\n4ff4');   // one blit digit per pixel
image.drawImage(new Term(), smiley, { x: 2, y: 1 });
```

## loadNfp {#loadNfp}

```ts
import image from 'image';
import { Term } from 'term';

const logo = image.loadNfp('/home/logo.nfp');   // drawn with paint
image.drawImage(new Term(), logo, { x: 0, y: 0 });
```

## parseNft {#parseNft}

```ts
import image from 'image';
import { Term } from 'term';

const title = image.parseNft('\x1F4\x1EfWARNING');   // yellow on black
image.drawImage(new Term(), title, { x: 0, y: 0 });
```

## loadNft {#loadNft}

```ts
import image from 'image';
import { Term } from 'term';

image.drawImage(new Term(), image.loadNft('/home/banner.nft'), { x: 1, y: 1 });
```

## blitDigit {#blitDigit}

```ts
import image from 'image';
import { ColorIndex } from 'term';

const row = image.blitDigit(ColorIndex.RED).repeat(8);   // a red row of an .nfp file
console.log(row);   // eeeeeeee
```

## drawPixel {#drawPixel}

```ts
import image from 'image';
import { ColorIndex, Term } from 'term';

image.drawPixel(new Term(), { x: 10, y: 4 }, ColorIndex.LIME);
```

## drawLine {#drawLine}

```ts
import image from 'image';
import { ColorIndex, Term } from 'term';

const term = new Term();
const { width } = term.getSize();
image.drawLine(term, { x: 0, y: 2 }, { x: width - 1, y: 2 }, ColorIndex.GRAY);   // a divider
```

## drawBox {#drawBox}

```ts
import image from 'image';
import { ColorIndex, Term } from 'term';

image.drawBox(new Term(), { x: 2, y: 2 }, { x: 20, y: 8 }, ColorIndex.WHITE);
```

## drawFilledBox {#drawFilledBox}

```ts
import image from 'image';
import { ColorIndex, Term } from 'term';

image.drawFilledBox(new Term(), { x: 4, y: 3 }, { x: 14, y: 5 }, ColorIndex.BLUE);   // a button
```

## drawImage {#drawImage}

```ts
import image from 'image';
import { Term } from 'term';

const term = new Term();
const picture = image.loadNfp('/home/house.nfp');
image.drawImage(term, picture, { x: Math.floor((term.getSize().width - picture[0].length) / 2), y: 1 });
```
