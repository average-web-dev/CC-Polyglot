// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// An event-driven program: listeners, timers, the terminal; it ends with process.exit().
import system from 'system';
import { Term } from 'term';
import { setTimeout as sleep } from 'timers/promises';

export async function main(): Promise<void> {
    let term = new Term();
    let draw = () => {
        term.clear();
        term.setCursorPos({ x: 1, y: 1 });
        process.stdout.write(new Date(system.epoch('utc')).toISOString() + '\n');
    };
    draw();
    let timer = setInterval(draw, 1000);

    system.on('monitor_touch', (side, x, y) => console.log(side, x + y));
    process.stdin.setRawMode(true);
    process.stdin.on('keydown', (event) => {
        if (event.key === 'q') {
            clearInterval(timer);
            process.exit(0);
        }
    });
    process.on('exit', (code) => console.log('bye', code));
    await sleep(50);
}
