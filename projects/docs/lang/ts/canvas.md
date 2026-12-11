<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# canvas

## Introduction {#_intro}

<!-- seed -->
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
