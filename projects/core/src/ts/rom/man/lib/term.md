# term

Drawing on a terminal: `import { Term, ColorIndex } from 'term'`; `new Term()` uses the program's stdin / stdout.

- Size and cursor: `getSize()`, `getCursorPos()`, `setCursorPos({ x, y })`, `setCursorBlink(on)`.
- Text: `write(text)`, `print(text)`, `clear()`, `clearLine()`, `scroll(n)`, `blit(text, fg, bg)`.
- Colours: `setTextColor(ColorIndex.RED)`, `setBackgroundColor(…)`, `isColor()`, `setPaletteColor(index, color)`,
  `resetPalette()`.
- Helpers: `tabulate(...rows)` (columns), `page(text)` (a screen at a time).
- Input: `readKey()`, `readChar()`, `readLine()`, `readInput()` block until a key, character, line or event arrives.

`ColorIndex` names the 16 colours (`WHITE`, `ORANGE`, `MAGENTA`, … `BLACK`); `Key` the physical keys.
