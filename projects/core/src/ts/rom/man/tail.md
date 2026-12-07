`tail -5` is the same as `tail -n 5`.

`-c` counts bytes: a cut through a character of several bytes shows as `�`.

With `-f` the files are looked at again and again (`-s` sets how often); what was appended is printed. A file that got
shorter or was written anew is read from its start (`file truncated`), as after a log was rotated. A file that
disappears is followed again when it is back (`has appeared`). `-F` also waits for files that do not exist at the start.
`-f` does nothing for stdin, which is read to its end.
