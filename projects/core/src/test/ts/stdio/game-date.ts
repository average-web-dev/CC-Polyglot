// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// system.gameDate (#63): the world's day and time as a Date in UTC, and the programs that show it. Run by
// StdioLibraryTest on day 3 at 18:30.

import * as prelude from './prelude';
import system from 'system';
import { spawnSync } from 'child_process';

const eq = prelude.eq;

// bash (for the programs) needs `env` from /rom/lang/js/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lang/js/lib') < 0) require.paths.push('/rom/lang/js/lib');

eq(system.day(), 3);
eq(system.time(), 18.5);

let date = system.gameDate();
assert(date instanceof Date, 'a Date');
// Day 1 is 1970-01-01, so day 3 is the 3rd; the time of day is the UTC time.
eq(date.toISOString(), '1970-01-03T18:30:00.000Z');
eq(date.getUTCHours(), 18);
eq(date.getUTCMinutes(), 30);
eq(date.getTime(), system.epoch('ingame') - 86400000, 'one day less than epoch("ingame")');
assert(system.gameDate() !== date, 'a new Date on every call');

let time = spawnSync('/rom/lang/js/os/bin/time', [], { stdio: 'pipe' });
eq(time.stdout, 'The time is 6:30 PM on Day 3\n', time.stderr);
let game = spawnSync('/rom/lang/js/os/bin/date', ['-g', '+%F %H:%M day %j'], { stdio: 'pipe' });
eq(game.stdout, '1970-01-03 18:30 day 3\n', game.stderr);
eq(spawnSync('/rom/lang/js/os/bin/date', ['-g'], { stdio: 'pipe' }).stdout, 'Day 3 18:30\n');
eq(spawnSync('/rom/lang/js/os/bin/date', ['-g', '-I'], { stdio: 'pipe' }).stdout, '1970-01-03\n', 'the calendar of gameDate');
