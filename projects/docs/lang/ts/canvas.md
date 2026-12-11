<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# canvas

## Introduction {#_intro}

```ts
import { Canvas } from 'canvas';
import { ColorIndex } from 'term';

const canvas = new Canvas();               // takes process.stdout's display until close() or the program's end
canvas.circle(150, 85, 40, ColorIndex.YELLOW, { fill: true });
canvas.line(0, 0, canvas.width - 1, canvas.height - 1, '#ff8000', { thickness: 2 });
canvas.text(4, 4, 'Score: 3', ColorIndex.WHITE);
canvas.render();                           // shows what changed since the last render()
process.stdin.on('data', () => process.exit());
```

```ts
import { Canvas } from 'canvas';
import { ColorIndex } from 'term';

const canvas = new Canvas();
canvas.on('mouse', (e) => {
    if (e.action === 'press' || e.action === 'drag') {
        canvas.circle(e.x, e.y, 2, ColorIndex.RED, { fill: true });
        canvas.render();
    }
});
```

## CHAR_WIDTH {#CHAR_WIDTH}

```ts
import { CHAR_HEIGHT, CHAR_WIDTH } from 'canvas';

const column = 10;
const row = 3;
console.log(`cell ${column}, ${row} starts at pixel ${column * CHAR_WIDTH}, ${row * CHAR_HEIGHT}`);
```

## CHAR_HEIGHT {#CHAR_HEIGHT}

```ts
import { CHAR_HEIGHT } from 'canvas';

console.log(`a line of text is ${CHAR_HEIGHT} pixels high`);
```

## Canvas {#Canvas}

```ts
import { Canvas } from 'canvas';
import peripheral from 'peripheral';
import { TTY } from 'tty';

const [monitor] = peripheral.find('monitor');
const canvas = new Canvas({ output: TTY.from(monitor.getTty()).stdout, background: '#000000' });
canvas.clear();
canvas.render();
```

## Canvas.width {#Canvas.width}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.line(0, 0, canvas.width - 1, 0, 0xffffff);   // across the top
canvas.render();
```

## Canvas.height {#Canvas.height}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.rect(0, canvas.height - 10, canvas.width, 10, '#3366cc', { fill: true });   // a floor
canvas.render();
```

## Canvas.columns {#Canvas.columns}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
console.error(`${canvas.columns} × ${canvas.rows} cells`);
```

## Canvas.rows {#Canvas.rows}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.text(0, (canvas.rows - 1) * 9, 'status line', 0xffffff);
canvas.render();
```

## Canvas.background {#Canvas.background}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas({ background: '#202040' });
console.error(canvas.background);   // the palette index nearest to dark blue
canvas.clear();
canvas.render();
```

## Canvas.colorIndex {#Canvas.colorIndex}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
const sky = canvas.colorIndex('#87ceeb');   // the nearest palette colour
canvas.clear(sky);
canvas.render();
```

## Canvas.setPixel {#Canvas.setPixel}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
for (let i = 0; i < 200; i++) {
    canvas.setPixel(Math.floor(Math.random() * canvas.width), Math.floor(Math.random() * canvas.height), 0xffffff);
}
canvas.render();   // a starry sky
```

## Canvas.getPixel {#Canvas.getPixel}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.on('mouse', (event) => {
    if (event.action === 'press') console.error(`colour ${canvas.getPixel(event.x, event.y)}`);
});
```

## Canvas.getPixels {#Canvas.getPixels}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
const saved = canvas.getPixels();   // the whole canvas
canvas.clear(0);
canvas.putPixels(0, 0, canvas.width, saved);   // and back
canvas.render();
```

## Canvas.putPixels {#Canvas.putPixels}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
const size = 16;
const checker = Array.from({ length: size * size }, (_, i) => ((i % size) + Math.floor(i / size)) % 2 === 0 ? 0 : 15);
canvas.putPixels(20, 20, size, checker);
canvas.render();
```

## Canvas.clear {#Canvas.clear}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.clear('#000000');
canvas.render();
```

## Canvas.line {#Canvas.line}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.line(10, 10, 100, 60, '#ff8000', { thickness: 3 });
canvas.render();
```

## Canvas.rect {#Canvas.rect}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.rect(20, 20, 80, 30, 0x33cc33, { fill: true });
canvas.rect(20, 20, 80, 30, 0xffffff);   // an outline around it
canvas.render();
```

## Canvas.circle {#Canvas.circle}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.circle(canvas.width / 2, canvas.height / 2, 30, '#ffd700', { fill: true });   // a sun
canvas.render();
```

## Canvas.floodFill {#Canvas.floodFill}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.circle(60, 60, 25, 0xffffff);
canvas.floodFill(60, 60, '#ff0000');   // fill the inside
canvas.render();
```

## Canvas.text {#Canvas.text}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
const end = canvas.text(4, 4, 'Score: ', 0xffffff);
canvas.text(end, 4, '42', '#ffd700', '#000000');   // continue where the first text ended
canvas.render();
```

## Canvas.drawImage {#Canvas.drawImage}

```ts
import { Canvas } from 'canvas';
import image from 'image';

const canvas = new Canvas();
canvas.drawImage(10, 10, image.loadNfp('/home/sprite.nfp'));
canvas.drawImage(60, 10, ['#ff0000', null, '#ff0000', null, '#ff0000', null], { width: 3 });   // a flat image
canvas.render();
```

## Canvas.getPaletteColor {#Canvas.getPaletteColor}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
console.error(canvas.getPaletteColor(14).toString());   // orange by default
```

## Canvas.setPaletteColor {#Canvas.setPaletteColor}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.setPaletteColor(1, '#8b0000');   // index 1 shows dark red on this display
canvas.clear(1);
canvas.render();
```

## Canvas.resetPalette {#Canvas.resetPalette}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.setPaletteColor(0, '#101030');
canvas.resetPalette();
```

## Canvas.adaptPalette {#Canvas.adaptPalette}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
const sunset = Array.from({ length: 64 }, (_, i) => `#ff${(i * 4).toString(16).padStart(2, '0')}40`);
canvas.adaptPalette(sunset);   // the 16 colours that show these best
canvas.drawImage(0, 0, sunset, { width: 64, dither: true });
canvas.render();
```

## Canvas.render {#Canvas.render}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
let x = 0;
setInterval(() => {
    canvas.clear();
    canvas.rect(x, 50, 10, 10, 0xffffff, { fill: true });
    canvas.render();   // only the changed rectangle is sent
    x = (x + 2) % canvas.width;
}, 50);
```

## Canvas.close {#Canvas.close}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.circle(50, 50, 20, 0xff0000, { fill: true });
canvas.render();
setTimeout(() => canvas.close(), 5000);   // the shell's text comes back
```

## Canvas.on {#Canvas.on}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.on('mouse', (event) => {
    if (event.action === 'press' || event.action === 'drag') {
        canvas.circle(event.x, event.y, 2, 0xffffff, { fill: true });
        canvas.render();
    }
});
canvas.on('resize', () => canvas.render());
```

## Canvas.once {#Canvas.once}

```ts
import { Canvas } from 'canvas';

const canvas = new Canvas();
canvas.text(4, 4, 'Click to start', 0xffffff);
canvas.render();
canvas.once('mouse', () => {
    canvas.clear();
    canvas.render();
});
```

