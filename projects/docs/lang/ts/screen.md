<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# screen

## activate {#activate}

```ts
import screen from 'screen';

if (!screen.isActive()) screen.activate();   // take the display back from the boot menu or a framebuffer
```

## isActive {#isActive}

```ts
import screen from 'screen';

console.log(screen.isActive() ? 'consoles are shown' : 'something else has the display');
```

## getConsoles {#getConsoles}

```ts
import screen from 'screen';

screen.getConsoles().forEach((tty, index) => console.log(`console ${index}: ${tty.getSize().columns} columns`));
```

## getConsole {#getConsole}

```ts
import screen from 'screen';

const second = screen.getConsole(1);   // consoles count from 0
second.getStdout().write('Hello from another console\n');
```

## getConsoleCount {#getConsoleCount}

```ts
import screen from 'screen';

console.log(`${screen.getConsoleCount()} consoles (switch with Alt+F1 …)`);
```

## getVisible {#getVisible}

```ts
import screen from 'screen';

console.log(`console ${screen.getVisible()} is on screen`);
```

## show {#show}

```ts
import screen from 'screen';

screen.show((screen.getVisible() + 1) % screen.getConsoleCount());   // the next console
```

## isColor {#isColor}

```ts
import screen from 'screen';

console.log(screen.isColor() ? 'an advanced computer' : 'black and white only');
```
