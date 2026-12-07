`tail -5` is the same as `tail -n 5`.

With `-f` the files are looked at again and again (`-s` sets how often); what was appended is printed. A file that got
shorter is read from its start again (`file truncated`), as after a log was rotated. `-F` also waits for files that do
not exist yet or disappear. `-f` does nothing for stdin, which is read to its end.
