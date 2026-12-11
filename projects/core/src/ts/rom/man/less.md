## Keys

- arrows, `j`, `k`, Enter: one line
- Space, `f`, Page Down / `b`, Page Up: one screen; `d`, `u`: half a screen
- `g`, Home / `G`, End: the start / the end
- `/pattern` then Enter: search (a regular expression); `n` / `N`: the next / previous match
- `q`, Esc, Ctrl+C: quit; Ctrl+Z: stop (`fg` continues)

Stdin is shown once it has ended: for a file that is still growing use `tail -f`. A pager started with `&` stops until
`fg` brings it to the foreground. Several files are shown as one text. With stdin from a pipe the keys are read from the terminal. Off a terminal the
text is copied as it is. See also `more`.
