<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# printer

## write {#write}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
if (printer.newPage()) {
    printer.write('Shopping list');
    printer.endPage();
}
```

## getCursorPos {#getCursorPos}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
printer.newPage();
printer.write('Hello');
const { x, y } = printer.getCursorPos();   // { x: 5, y: 0 }
console.log(x, y);
```

## setCursorPos {#setCursorPos}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
printer.newPage();
['coal', 'iron', 'gold'].forEach((line, row) => {
    printer.setCursorPos({ x: 0, y: row });
    printer.write(`- ${line}`);
});
printer.endPage();
```

## getPageSize {#getPageSize}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
printer.newPage();
const { width, height } = printer.getPageSize();   // 25 × 21
console.log(width, height);
```

## newPage {#newPage}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
if (!printer.newPage()) console.error('Out of paper or ink.');
```

## endPage {#endPage}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
printer.newPage();
printer.write('Done.');
printer.endPage();   // the page goes to the output tray
```

## setPageTitle {#setPageTitle}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
printer.newPage();
printer.setPageTitle('Mine report');
printer.endPage();
```

## getInkLevel {#getInkLevel}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
if (printer.getInkLevel() === 0) console.log('Put a dye in the printer.');
```

## getPaperLevel {#getPaperLevel}

```ts
import peripheral from 'peripheral';

const [printer] = peripheral.find('printer');
console.log(`${printer.getPaperLevel()} sheets left`);
```
