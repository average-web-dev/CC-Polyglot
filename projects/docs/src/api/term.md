---
module: term
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# term

<!-- seed -->
Drawing on a terminal: `import { Term, ColorIndex } from 'term'`; `new Term()` uses the program's stdin / stdout.

- Size and cursor: `getSize()`, `getCursorPos()`, `setCursorPos({ x, y })`, `setCursorBlink(on)`.
- Text: `write(text)`, `print(text)`, `clear()`, `clearLine()`, `scroll(n)`, `blit(text, fg, bg)`.
- Colours: `setTextColor(ColorIndex.RED)`, `setBackgroundColor(…)`, `isColor()`, `setPaletteColor(index, color)`,
  `resetPalette()`.
- Helpers: `tabulate(...rows)` (columns), `page(text)` (a screen at a time).
- Input: `readKey()`, `readChar()`, `readLine()`, `readInput()` block until a key, character, line or event arrives.

`ColorIndex` names the 16 colours (`WHITE`, `ORANGE`, `MAGENTA`, … `BLACK`); `Key` the physical keys.

## ColorIndex {#ColorIndex}

<!-- seed -->


## Key {#Key}

<!-- seed -->
The physical keys: compare `event.code` against these.

## InputType {#InputType}

<!-- seed -->


## MouseAction {#MouseAction}

<!-- seed -->


## MouseButton {#MouseButton}

<!-- seed -->

