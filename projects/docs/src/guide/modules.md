---
title: Modules
description: Load the computer's modules and split your own programs into modules, with import or require.
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Modules
A module is a file of code that other code loads: the computer's own modules (`fs`, `turtle`, `util`, …) or files of your
own that several programs share. Modules work as in Node.js: with `import` (ES modules) or with `require` (CommonJS).

## Loading the computer's modules
Every module of the computer is loaded by its name:

```ts
import fs from 'fs';
import { join } from 'path';
import * as util from 'util';

let text = fs.readFileSync(join('/rom', 'motd.txt'), 'utf8');
console.log(util.inspect(text));
```

The three forms are equivalent; use the one you like. In a file without `import` and `export`, `require` does the same:

```js
const fs = require('fs');
const { join } = require('path');
```

Modules that Node.js has too (`fs`, `path`, `util`, `events`, `readline`, `child_process`, `timers`, …) can also be
loaded with the `node:` prefix (`import fs from 'node:fs'`), so code written for Node.js finds them.

Most modules exist twice: `fs` blocks until an operation is done, `fs/promises` returns a promise instead
([`await`](#blocking-and-promises) it). The same goes for `turtle/promises`, `redstone/promises`, `peripheral/promises`
and the other modules of the computer's hardware.

### Modules of a device
`turtle`, `pocket` and `commands` only exist on their device: a turtle, a pocket computer, a command computer; so does
`player`, the player carrying a pocket computer. On any other computer, loading them fails with an error whose `code` is
`MODULE_NOT_FOUND`. A program that should also run elsewhere loads them in a `try`:

```ts
let turtle: typeof import('turtle') | undefined;
try {
    turtle = (await import('turtle')).default;
} catch {
    turtle = undefined;
}

if (turtle === undefined) console.log('Not a turtle: nothing to dig.');
else turtle.dig();
```

## Modules of your own
Let's write a small module that draws a line of text centred on the screen. It goes into a file `lib/banner.js`:

```js file=lib/banner.js
import { Term } from 'term';

const term = new Term();

/**
 * Clear the screen and write `text` in the middle of its first line.
 * @param {string} text
 */
export function banner(text) {
    let { width } = term.getSize();
    term.clear();
    term.setCursorPos({ x: Math.max(0, Math.floor((width - text.length) / 2)), y: 0 });
    term.write(text);
}
```

A program loads it by its path, relative to the program's own file:

```js
import { banner } from './lib/banner.js';

banner('Welcome!');
```

A path that starts with `./`, `../` or `/` is a file; the `.js` can be left out, and a directory stands for its
`index.js`. A name without a path (`fs`, `banner`) is looked up among the computer's modules and then in the directories
of `require.paths` (`/rom/lib` at first). A program can add a directory of its own there:

```js no-check
require.paths.push('/lib');
const { banner } = require('banner');
```

A module runs once: every program that loads it in the same process gets the same exports. `require.uncached(path)`
loads a file anew, for example after you changed it.

### ES modules and CommonJS
A `.js` file with `import` or `export` is an ES module, any other `.js` file is a CommonJS module (`module.exports`,
`exports.x`). `.mjs` files are always ES modules, `.cjs` files always CommonJS. The two mix as in Node.js: `import` of a
CommonJS module gives its `module.exports` as the default export, and `require` of an ES module returns its exports
(unless it uses a top-level `await`).

## Blocking and promises {#blocking-and-promises}
`fs.readFileSync(…)`, `turtle.forward()` and the other blocking functions wait until their work is done, so a program
that does one thing after the other reads like a list of steps. While a call waits, nothing else of that program runs;
other programs on the computer go on.

The `/promises` modules return promises instead, which suits programs that wait for several things at once:

```ts
import { readFile } from 'fs/promises';

let [motd, help] = await Promise.all([readFile('/rom/motd.txt', 'utf8'), readFile('/rom/man/bash.md', 'utf8')]);
console.log(motd.length + help.length);
```

Top-level `await` works in ES modules, so a program can `await` without wrapping its code in a function.
