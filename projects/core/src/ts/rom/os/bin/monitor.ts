// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// monitor — run a program on a monitor, or change a monitor's text scale:
//
//   monitor <name> <program> [args…]     run the program with the monitor's TTY as its stdin/stdout/stderr
//   monitor scale <name> <0.5-5>         set the text scale (in steps of 0.5)
//
// The program draws on the monitor and gets touches as mouse input (after CSI.mouse(true)) and size changes as
// stdout 'resize'; a monitor has no keyboard.

import peripheral from 'peripheral';
import { spawnSync } from 'child_process';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'monitor',
    description: 'Run a program on a monitor (its TTY is the program\'s stdin, stdout and stderr; touches arrive as '
        + 'mouse input), or with `monitor scale <name> <0.5-5>` set its text scale.',
    positionals: [
        { name: 'name', required: true, description: 'The monitor: id, /dev path or side (or `scale`)',
            complete: (partial: string) => ['scale'].filter((word) => word.startsWith(partial)).concat(monitors(partial)) },
        { name: 'program', required: true, complete: 'program' },
        { name: 'args', variadic: true, passthrough: true },
    ],
    examples: ['monitor right worm', 'monitor scale right 0.5'],
});

/** The monitors' ids and /dev paths starting with `partial`. */
function monitors(partial: string): string[] {
    let names: string[] = [];
    for (let device of peripheral.list()) {
        if (device.types.indexOf('monitor') < 0) continue;
        for (let name of [device.id, device.path]) if (name !== undefined && name.startsWith(partial)) names.push(name);
    }
    return names;
}

export function main(argv: string[]): void {
    if (argv[0] === 'scale' && argv.length === 3) return scale(argv[1]!, argv[2]!);
    let args = command.parse(argv);
    let { name, program, args: rest } = args.positionals;
    if (!peripheral.hasType(name, 'monitor')) return fail(`monitor: ${name}: No monitor`);
    let tty = peripheral.call(name, 'getTty') as TtyHandle;
    let result = spawnSync(program, rest, { stdio: tty });
    if (result.error !== undefined) return fail(`monitor: ${program}: command not found`);
    process.exitCode = result.status ?? 1;
}

function scale(name: string, value: string): void {
    if (!peripheral.hasType(name, 'monitor')) return fail(`monitor: ${name}: No monitor`);
    let scale = Number(value);
    if (!(scale >= 0.5 && scale <= 5 && scale * 2 === Math.round(scale * 2))) {
        return fail(`monitor: ${value}: Not a scale from 0.5 to 5 in steps of 0.5`);
    }
    peripheral.call(name, 'setTextScale', scale);
}

function fail(message: string): void {
    console.error(message);
    process.exitCode = 1;
}
