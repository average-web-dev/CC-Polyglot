// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// ps — the running programs: PID, PPID, PGID, TTY ('?' without one, as a service), STAT (R running, T stopped,
// s for a session leader), how long they run (TIME, m:ss) and the command line (a service's name in brackets after it).

import system from 'system';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'ps',
    description: 'List the running programs: PID, PPID, PGID, TTY, STAT (R running, T stopped, s session leader), '
        + 'TIME and the command line.',
});

/** Milliseconds as m:ss (h:mm:ss from an hour on). */
function duration(ms: number): string {
    let seconds = Math.max(0, Math.floor(ms / 1000));
    let pad = (n: number) => String(n).padStart(2, '0');
    let h = Math.floor(seconds / 3600), m = Math.floor(seconds / 60) % 60, s = seconds % 60;
    return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${m}:${pad(s)}`;
}

/** The command line: the program's name (without /rom/…/ and .js) and its arguments. */
function commandLine(info: ProcessInfo): string {
    if (info.pid === 0) return '[os]';
    let [, program = '?', ...args] = info.argv;
    let line = [program.replace(/^.*\//, '').replace(/\.js$/, ''), ...args].join(' ');
    return info.service === undefined ? line : `${line} [${info.service}]`;
}

export function main(argv: string[]): void {
    command.parse(argv);
    let now = Date.now();
    let rows = system.processes().map((info) => [
        String(info.pid), String(info.ppid), String(info.pgid), info.tty === null ? '?' : String(info.tty),
        (info.state === 'stopped' ? 'T' : 'R') + (info.pid === info.sid && info.pid !== 0 ? 's' : ''),
        duration(now - info.startTime), commandLine(info),
    ]);
    let header = ['PID', 'PPID', 'PGID', 'TTY', 'STAT', 'TIME', 'CMD'];
    let widths = header.map((title, i) => Math.max(title.length, ...rows.map((row) => row[i].length)));
    for (let row of [header, ...rows]) {
        // Numbers right-aligned, the command left as it is.
        console.log(row.map((cell, i) => (i < row.length - 1 ? cell.padStart(widths[i]) : cell)).join('  '));
    }
}
