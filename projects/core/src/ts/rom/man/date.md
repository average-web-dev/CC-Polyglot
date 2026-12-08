## Format

`%Y %y %C` year, `%m %b %B` month, `%d %e %j` day, `%a %A %u %w` weekday, `%H %I %M %S %p` time, `%F` = `%Y-%m-%d`,
`%T` = `%H:%M:%S`, `%R` = `%H:%M`, `%D` = `%m/%d/%y`, `%s` seconds since 1970, `%z %Z` the time zone, `%n %t %%`. `%-d` leaves out the padding, `%_d` pads with spaces, `%0e` with zeros.

`-d` takes `@seconds` or an ISO date (`2026-12-07`, `2026-12-07 14:00`), which without a zone is local time.

The time zone is the server's. The date cannot be set.

With `-g` the time is the world's (`Day 3 18:30`, the same clock as `time`): `%H`, `%M`, `%S` are its time and `%j` its
day number; the calendar fields are those of `system.gameDate()`, where day 1 is 1970-01-01.
