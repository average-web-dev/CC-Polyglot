## Format

`%Y %y %C` year, `%m %b %B` month, `%d %e %j` day, `%a %A %u %w` weekday, `%H %I %M %S %p` time, `%F` = `%Y-%m-%d`,
`%T` = `%H:%M:%S`, `%R` = `%H:%M`, `%D` = `%m/%d/%y`, `%s` seconds since 1970, `%z %Z` the time zone, `%n %t %%`.

The time zone is the server's. The date cannot be set.

With `-g` the time is the world's (`Day 3 18:30`, the same clock as `time`): `%H`, `%M`, `%S` are its time and `%j` its
day number; the calendar fields mean nothing there.
