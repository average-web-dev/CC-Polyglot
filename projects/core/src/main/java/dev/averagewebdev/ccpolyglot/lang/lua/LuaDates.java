// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.Varargs;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.Locale;

/** {@code os.date} and {@code os.time} of Lua, in UTC: a computer has no time zone (as GraalJS's processes). */
final class LuaDates {
    private LuaDates() {
    }

    /** {@code os.date(format, time)}: a leading {@code !} is allowed and changes nothing; {@code *t} is a table. */
    static LuaValue date(String format, long seconds) throws LuaError {
        var date = ZonedDateTime.ofInstant(Instant.ofEpochSecond(seconds), ZoneOffset.UTC);
        if (format.startsWith("!")) format = format.substring(1);
        if (format.startsWith("*t")) {
            var table = new LuaTable(0, 9);
            table.rawset("year", ValueFactory.valueOf(date.getYear()));
            table.rawset("month", ValueFactory.valueOf(date.getMonthValue()));
            table.rawset("day", ValueFactory.valueOf(date.getDayOfMonth()));
            table.rawset("hour", ValueFactory.valueOf(date.getHour()));
            table.rawset("min", ValueFactory.valueOf(date.getMinute()));
            table.rawset("sec", ValueFactory.valueOf(date.getSecond()));
            table.rawset("wday", ValueFactory.valueOf(date.getDayOfWeek().getValue() % 7 + 1));
            table.rawset("yday", ValueFactory.valueOf(date.getDayOfYear()));
            table.rawset("isdst", ValueFactory.valueOf(false));
            return table;
        }
        var out = new StringBuilder();
        for (var i = 0; i < format.length(); i++) {
            var c = format.charAt(i);
            if (c != '%' || i + 1 == format.length()) {
                out.append(c);
                continue;
            }
            var spec = format.charAt(++i);
            switch (spec) {
                case 'a' -> out.append(date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ROOT));
                case 'A' -> out.append(date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.ROOT));
                case 'b', 'h' -> out.append(date.getMonth().getDisplayName(TextStyle.SHORT, Locale.ROOT));
                case 'B' -> out.append(date.getMonth().getDisplayName(TextStyle.FULL, Locale.ROOT));
                case 'c' -> out.append(LuaValues.text(date("%a %b %d %H:%M:%S %Y", seconds)));
                case 'd' -> out.append(two(date.getDayOfMonth()));
                case 'D', 'x' -> out.append(two(date.getMonthValue())).append('/').append(two(date.getDayOfMonth()))
                    .append('/').append(two(date.getYear() % 100));
                case 'F' -> out.append(date.getYear()).append('-').append(two(date.getMonthValue())).append('-')
                    .append(two(date.getDayOfMonth()));
                case 'H' -> out.append(two(date.getHour()));
                case 'I' -> out.append(two((date.getHour() + 11) % 12 + 1));
                case 'j' -> out.append(String.format(Locale.ROOT, "%03d", date.getDayOfYear()));
                case 'm' -> out.append(two(date.getMonthValue()));
                case 'M' -> out.append(two(date.getMinute()));
                case 'p' -> out.append(date.getHour() < 12 ? "AM" : "PM");
                case 'S' -> out.append(two(date.getSecond()));
                case 'T', 'X' -> out.append(two(date.getHour())).append(':').append(two(date.getMinute())).append(':')
                    .append(two(date.getSecond()));
                case 'w' -> out.append(date.getDayOfWeek().getValue() % 7);
                case 'y' -> out.append(two(date.getYear() % 100));
                case 'Y' -> out.append(date.getYear());
                case 'z' -> out.append("+0000");
                case 'Z' -> out.append("UTC");
                case '%' -> out.append('%');
                default -> throw new LuaError("bad argument #1 to 'date' (invalid conversion specifier '%" + spec + "')");
            }
        }
        return LuaValues.utf8(out.toString());
    }

    /** {@code os.time{…}}: year, month, day, hour, min, sec (UTC) as seconds since the epoch. */
    static double time(Varargs args) throws LuaError {
        var date = ZonedDateTime.of(args.arg(1).checkInteger(), 1, 1, 0, 0, 0, 0, ZoneOffset.UTC)
            .plusMonths(args.arg(2).checkInteger() - 1L)
            .plusDays(args.arg(3).checkInteger() - 1L)
            .plusHours(args.arg(4).checkInteger())
            .plusMinutes(args.arg(5).checkInteger())
            .plusSeconds(args.arg(6).checkInteger());
        return date.toEpochSecond();
    }

    private static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }
}
