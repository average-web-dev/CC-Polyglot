## Keys

- arrows, Home, End, Page Up, Page Down: move
- typing, Enter, Backspace, Delete: change the text; Tab inserts spaces (`edit.tabSize` in `config`, 4 by default)
- Ctrl+S: save; Ctrl+Q: quit (without asking about unsaved changes); Ctrl+Z: stop (`fg` continues)
- Esc: the menu at the bottom (Save, Exit): Left / Right choose, Enter runs, Esc closes it

Pasted text is inserted at the cursor. The bottom row shows the file (`*` in front when it has unsaved changes) and
the cursor's `line:column`.

On a color screen the text is colored by its language, as in `vi`: JavaScript, TypeScript, JSON, shell scripts and
Markdown, found from the file's extension or its `#!` line.

`edit` is the simple editor on purpose: no undo, search, selection or mouse. `vi` has all of them.
