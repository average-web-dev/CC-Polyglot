## Modes

vi starts in **Normal mode**, where keys are commands. `i`, `a`, `o` and the others below switch to **Insert mode**,
where keys type text; Esc goes back. `:` reads a command line at the bottom, `/` and `?` a search. The bottom row
shows the mode, messages (errors in red), the keys of a command typed so far, `[+]` for unsaved changes and the
cursor's `line,col`.

- Insert: `i` `a` (before / after the cursor), `I` `A` (line start / end), `o` `O` (a new line below / above), `R`
  (Replace: typing overwrites). A count repeats what was typed: `3ix<Esc>` inserts `xxx`.
- Visual: `v` (characters), `V` (lines), Ctrl+V (a block of columns); `gv` selects the last selection again.

Ctrl+Z in Normal or Visual mode stops vi, as in a shell; `fg` continues it.

## Moving

Counts go before a motion: `3j`, `2w`.

- `h` `j` `k` `l` or the arrows; `0` `^` `$` `g_` (line start, first non-blank, end, last non-blank)
- `w` `b` `e` `ge` (words), `W` `B` `E` `gE` (runs of non-blanks), Ctrl+Left / Right
- `gg` `G` (first / last line, or line *n* with a count), `{` `}` (paragraphs), `%` (the matching bracket)
- `f` `F` `t` `T` and a character (on the line), `;` `,` (again, either way)
- `H` `M` `L` (top, middle, bottom of the screen), `+` `-` Enter (next / previous line)
- Ctrl+F / Ctrl+B (a screen), Ctrl+D / Ctrl+U (half), Ctrl+E / Ctrl+Y (a line)

## Changing

- Operators: `d` (delete), `c` (change), `y` (yank), `>` `<` (shift), `g~` `gu` `gU` (case). Each takes a motion
  (`dw`, `c$`, `yG`), is doubled for whole lines (`dd`, `3yy`, `>>`), takes a text object (`diw`, `ca"`, `yi(`,
  `dap`: `iw aw iW aW i" a" i' a' i( a( i[ a[ i{ a{ i< a< ip ap`), or a search: `d/pattern` Enter, `c?pattern`
  Enter, `dn`.
- `x` `X` `s` `S` `D` `C` `Y` `p` `P` `J` `gJ` `~` `r`*c*
- `u` undo, Ctrl+R redo, `.` repeats the last change (a count replaces its own).
- Registers: `"x` before a command uses register *x*: `"a`–`"z` (`"A`–`"Z` append), `"0` the last yank, `"1`–`"9`
  the last deletions of whole lines, `"-` the last small deletion, `"_` throws the text away.
- In Visual mode the commands act on the selection: `d x y c s r p P > < ~ u U J`, `I` / `A` / `c` in a block type
  into every line of it, `o` goes to the other end, `:` runs an ex command on its lines.

## Searching

`/pattern` Enter searches forward, `?pattern` backward; `n` / `N` go to the next / previous match, `*` / `#` search
for the word under the cursor. Patterns are JavaScript regular expressions; `\<` and `\>` match word boundaries.
Searches wrap round the end of the file ('wrapscan').

## Marks

`m`*x* puts mark *x* (`a`–`z`) at the cursor. `'`*x* goes to its line, `` ` ``*x* to the mark itself; both are
motions (`d'a` deletes the lines up to mark a). Jumps (`G`, `gg`, searches, `%`, marks, `:`*n*) remember where they
started: `''` and ``` `` ``` go back there. Marks move along when lines are added or removed above them. `:marks`
lists them; `'a,'b` is a range in an ex command.

## Macros

`q`*x* records the keys typed into register *x*, `q` stops. `@`*x* runs them (with a count, that many times), `@@`
runs the last macro again, `@:` the last ex command. A macro is text in its register, with names for keys that type
no character (`<Esc>`, `<CR>`, `<C-r>`, `<lt>` for `<`): `"ap` puts it into the text, `"ay$` yanks an edited one
back. A failing search ends a macro.

## Completion

In Insert mode Ctrl+N completes the word before the cursor from the words of the text, nearest first going forward
(Ctrl+P: going backward). Inside the string of `require('…')`, `import('…')`, `import '…'` or `from '…'` it completes
module names instead: those on `require.paths`, or relative ones (`./`) next to the file. Ctrl+X Ctrl+F completes a
file name.

With several candidates a menu shows them and the first one is put into the text. Ctrl+N / Ctrl+P (or Down / Up) go
through them, past the end back to the word as typed; Ctrl+Y takes the candidate, Ctrl+E goes back to the typed word.
Any other key takes the candidate and then does what it does. Tab always types a tab.

## Syntax highlighting

On a color screen the text is colored by its language: JavaScript, TypeScript, JSON, shell scripts and Markdown,
found from the file's extension or its `#!` line. `:set filetype=`*name* (or `ft`) chooses another one (empty: none),
`:syntax off` and `:syntax on` switch the colors off and on. Comments are gray, strings red, numbers and constants
magenta, keywords yellow, types green, regular expressions orange, and the rest (escapes, `${…}`, shell variables,
Markdown markup) cyan.

## Ex commands

A range before a command is one or two lines: *n*, `.`, `$`, `'`*x* (a mark, `'<` / `'>` the last selection), each
with `+`*n* / `-`*n*, or `%` for all of them. Without one most commands work on the cursor's line.

- `:w` [*file*], `:q`, `:q!`, `:wq`, `:x`, `ZZ`, `ZQ`: write, quit (refused with unsaved changes), quit without
  writing, both
- `:e` [*file*], `:e!`: edit another file, or the same one as it is on disk
- `:s/pattern/replacement/flags` (`g` every match, `i` / `I` ignore case or not; `&` and `\1` in the replacement,
  `\r` a line break), `:s` and `:&&` repeat it
- `:d` [*x*], `:y` [*x*], `:>`, `:<`, `:j`, `:m` *line*, `:t` *line* (or `:co`): delete, yank, shift, join, move,
  copy
- `:`*n*: go to line *n*; `:noh`: no more highlighted search matches
- `:set` *option*, `:set no`*option*, `:set` *option*`!`, `:set` *option*`?`, `:set` *option*`=`*value*: `number`
  (`nu`), `relativenumber` (`rnu`), `ignorecase` (`ic`), `smartcase` (`scs`), `hlsearch` (`hls`), `wrapscan`
  (`ws`), `shiftwidth` (`sw`), `filetype` (`ft`); `:set` alone lists them
- `:syntax on` / `off`, `:marks`

## Mouse

A click puts the cursor there, dragging selects, a double click selects a word, a triple click a line; the wheel
scrolls.

## Not supported

Windows and several buffers, `:!` (running programs), folds, `:help`, file marks (`A`–`Z`), and a `.vimrc`. `vim` is
another name for `vi`; `edit` is the simpler editor.
