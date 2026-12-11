<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# term

## Term {#Term}

```ts
import { Term } from 'term';
import peripheral from 'peripheral';
import { TTY } from 'tty';

const here = new Term();   // this program's terminal
const [monitor] = peripheral.find('monitor');
const big = new Term(TTY.from(monitor.getTty()));   // a monitor
big.print('Hello, monitor!');
here.print('Hello, terminal!');
```

## Term.tty {#Term.tty}

```ts
import { Term } from 'term';

const term = new Term();
console.log(term.tty === undefined ? 'drawing on process.stdout' : 'drawing on a given TTY');
```

## Term.getSize {#Term.getSize}

```ts
import { Term } from 'term';

const term = new Term();
const { width, height } = term.getSize();
term.setCursorPos({ x: Math.floor((width - 5) / 2), y: Math.floor(height / 2) });
term.write('Hello');
```

## Term.setSize {#Term.setSize}

```ts
import { Term } from 'term';

const term = new Term();
term.setSize(20, 10);   // print() wraps at 20 columns from now on
term.print('A long sentence that wraps early, in a narrow column.');
```

## Term.isColor {#Term.isColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.setTextColor(term.isColor() ? ColorIndex.LIME : ColorIndex.WHITE);
term.print('Ready');
```

## Term.getCursorPos {#Term.getCursorPos}

```ts
import { Term } from 'term';

const term = new Term();
term.write('Name: ');
const { x, y } = term.getCursorPos();   // where the answer will go
console.log(x, y);
```

## Term.setCursorPos {#Term.setCursorPos}

```ts
import { Term } from 'term';

const term = new Term();
term.clear();
term.setCursorPos({ x: 0, y: 0 });   // from 0
term.write('Top left');
```

## Term.getCursorBlink {#Term.getCursorBlink}

```ts
import { Term } from 'term';

const term = new Term();
console.log(term.getCursorBlink());
```

## Term.setCursorBlink {#Term.setCursorBlink}

```ts
import { Term } from 'term';

const term = new Term();
term.setCursorBlink(false);   // a full-screen program with its own cursor
```

## Term.getTextColor {#Term.getTextColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
const before = term.getTextColor();
term.setTextColor(ColorIndex.RED);
term.print('Error!');
term.setTextColor(before);
```

## Term.setTextColor {#Term.setTextColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.setTextColor(ColorIndex.YELLOW);
term.print('Warning: low fuel');
```

## Term.getBackgroundColor {#Term.getBackgroundColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
if (term.getBackgroundColor() === ColorIndex.BLACK) term.setTextColor(ColorIndex.WHITE);
```

## Term.setBackgroundColor {#Term.setBackgroundColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.setBackgroundColor(ColorIndex.BLUE);
term.clear();   // the whole screen turns blue
```

## Term.setPaletteColor {#Term.setPaletteColor}

```ts
import { Color } from 'color';
import { ColorIndex, Term } from 'term';

const term = new Term();
term.setPaletteColor(ColorIndex.BLUE, Color.from('#1e3a8a'));   // a darker blue everywhere
```

## Term.getPaletteColor {#Term.getPaletteColor}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
console.log(term.getPaletteColor(ColorIndex.ORANGE)?.toString());   // #f2b233 by default
```

## Term.resetPalette {#Term.resetPalette}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.resetPalette(ColorIndex.BLUE);
term.resetPalette();   // every colour
```

## Term.write {#Term.write}

```ts
import { Term } from 'term';

const term = new Term();
term.setCursorPos({ x: 0, y: 0 });
term.write('Score: 12');   // cut off at the right edge, never wraps
```

## Term.print {#Term.print}

```ts
import { Term } from 'term';

const term = new Term();
term.print('First line');
term.print('Second line');
```

## Term.blit {#Term.blit}

```ts
import { Term } from 'term';

const term = new Term();
term.blit('RGB', 'e5d', 'fff');   // one colour per character: red, lime, green on black
```

## Term.clear {#Term.clear}

```ts
import { Term } from 'term';

const term = new Term();
term.clear();
term.setCursorPos({ x: 0, y: 0 });
```

## Term.clearLine {#Term.clearLine}

```ts
import { Term } from 'term';

const term = new Term();
term.setCursorPos({ x: 0, y: 5 });
term.clearLine();
term.write('updated status');
```

## Term.scroll {#Term.scroll}

```ts
import { Term } from 'term';

const term = new Term();
term.scroll(1);   // everything moves up one row
term.setCursorPos({ x: 0, y: term.getSize().height - 1 });
term.write('new bottom line');
```

## Term.tabulate {#Term.tabulate}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.tabulate(['bin', 'home'], ColorIndex.LIME, ['startup.js', 'notes.txt']);
```

## Term.page {#Term.page}

```ts
import fs from 'fs';
import { Term } from 'term';

const term = new Term();
term.page(fs.readFileSync('/rom/motd.txt', 'utf8'));   // a screen at a time
```

## Term.readInput {#Term.readInput}

```ts
import { InputType, Key, Term } from 'term';

const term = new Term();
for (let input = term.readInput(); input; input = term.readInput()) {
    if (input.type === InputType.KEY_DOWN && input.code === Key.ESCAPE) break;
    if (input.type === InputType.MOUSE) term.print(`click at ${input.x}, ${input.y}`);
}
```

## Term.readKey {#Term.readKey}

```ts
import { Key, Term } from 'term';

const term = new Term();
term.print('Press Enter to start, Q to quit');
const key = term.readKey();
if (key?.code === Key.KEY_Q) process.exit(0);
```

## Term.readChar {#Term.readChar}

```ts
import { Term } from 'term';

const term = new Term();
term.write('Continue? (y/n) ');
if (term.readChar() !== 'y') process.exit(1);
```

## Term.readLine {#Term.readLine}

```ts
import { Term } from 'term';

const term = new Term();
term.write('Name: ');
const name = term.readLine() ?? '';
term.print(`Hello, ${name}`);
```

## ColorIndex {#ColorIndex}

```ts
import { ColorIndex, Term } from 'term';

const term = new Term();
term.setTextColor(ColorIndex.ORANGE);
term.print('orange text');
```

## Key {#Key}

```ts
import { Key } from 'term';

process.stdin.setRawMode(true);
process.stdin.on('keydown', (event) => {
    if (event.code === Key.ARROW_UP) console.log('up');
    else if (event.code === Key.KEY_Q) process.exit(0);
});
```

## InputType {#InputType}

```ts
import { InputType, Term } from 'term';

const input = new Term().readInput();
if (input?.type === InputType.PASTE) console.log('pasted text');
```

## MouseAction {#MouseAction}

```ts
import { MouseAction } from 'term';
import { CSI } from 'tty';

process.stdout.write(CSI.mouse(true));
process.stdin.setRawMode(true);
process.stdin.on('mouse', (event) => {
    if (event.action === MouseAction.PRESS) console.log(`click at ${event.x}, ${event.y}`);
});
```

## MouseButton {#MouseButton}

```ts
import { MouseButton } from 'term';
import { CSI } from 'tty';

process.stdout.write(CSI.mouse(true));
process.stdin.setRawMode(true);
process.stdin.on('mouse', (event) => {
    if (event.button === MouseButton.RIGHT) console.log('context menu');
});
```

