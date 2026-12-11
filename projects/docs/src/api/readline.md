---
module: readline
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# readline

<!-- seed -->
Reading lines, as in Node: `import readline from 'readline'`.

- `createInterface({ input, output, prompt?, completer?, history?, historySize? })` returns an `Interface`.
- `rl.on('line', (line) => …)`, `rl.prompt()`, `rl.setPrompt(text)`, `rl.close()`, `rl.on('close', …)`.
- `rl.question(query)` blocks until a line is typed; with a callback it does not.
- `require('readline/promises')`: `await rl.question(query)`.

On a TTY the interface edits the line (arrows, Home / End, Ctrl+U, history with Up / Down, Tab completion).

## createInterface {#createInterface}

<!-- seed -->


## cursorTo {#cursorTo}

<!-- seed -->
Move the cursor (writes VT sequences to `stream`).

## moveCursor {#moveCursor}

<!-- seed -->


## clearLine {#clearLine}

<!-- seed -->


## clearScreenDown {#clearScreenDown}

<!-- seed -->


## promises {#promises}

<!-- seed -->

