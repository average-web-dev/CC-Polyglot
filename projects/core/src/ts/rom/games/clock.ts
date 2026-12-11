// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/clock.ts — an analog clock in pixels (#90, #91): the face fills the display, the second hand moves every
// second, and the bigger the display, the more detail (hour marks, ring, minute marks, the numbers 12/3/6/9, then all
// twelve). The digital time is shown below the face when there is room. Works on monitors too: `monitor right clock`.
//
//   clock [zone]   the time zone (default $TZ, else UTC), e.g. `clock Europe/Berlin`; q, Esc or Ctrl+C quits, Ctrl+Z
//                  stops it

import { Canvas, CHAR_HEIGHT, CHAR_WIDTH } from '/rom/lib/canvas';
import { ColorIndex } from '/rom/lib/term';
import { defineCommand } from 'util';
import { isQuit } from '/rom/lib/internal/games/app';
import { fail, isSuspendKey, suspend } from '/rom/lib/internal/program';

const BACKGROUND = ColorIndex.BLACK;
const MINUTE_MARK = ColorIndex.GRAY;
const RING = ColorIndex.GRAY;
const HOUR_MARK = ColorIndex.LIGHT_GRAY;
const HAND = ColorIndex.WHITE;
const SECOND_HAND = ColorIndex.RED;
const NUMBER = ColorIndex.WHITE;

/** The smallest radius (in pixels) for each detail. */
const RADIUS = { HANDS: 4, CENTRE: 16, HOUR_STROKES: 16, RING: 28, NUMBERS: 44, MINUTE_MARKS: 52, ALL_NUMBERS: 70 } as const;

export const command = defineCommand({
    name: 'clock',
    description: 'An analog clock in pixels, on the screen or a monitor. q, Esc or Ctrl+C quits.',
    positionals: [{ name: 'zone', description: 'The time zone, e.g. Europe/Berlin (default $TZ, else UTC)' }],
    examples: ['clock', 'clock America/New_York', 'monitor right clock'],
});

interface Time { hour: number; minute: number; second: number }

/** The hour, minute and second of a date in a time zone, or undefined if the zone is unknown. */
function zoneClock(zone: string): ((date: Date) => Time) | undefined {
    if (zone === 'UTC') return (date) => ({ hour: date.getUTCHours(), minute: date.getUTCMinutes(), second: date.getUTCSeconds() });
    let format: Intl.DateTimeFormat;
    try {
        format = new Intl.DateTimeFormat('en-GB', {
            timeZone: zone, hour12: false, hour: 'numeric', minute: 'numeric', second: 'numeric',
        });
    } catch {
        return undefined;
    }
    return (date) => {
        let time: Time = { hour: 0, minute: 0, second: 0 };
        for (let part of format.formatToParts(date)) {
            if (part.type === 'hour' || part.type === 'minute' || part.type === 'second') time[part.type] = Number(part.value) % (part.type === 'hour' ? 24 : 60);
        }
        return time;
    };
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let zone = args.positionals.zone ?? process.env.TZ ?? 'UTC';
    let clock = zoneClock(zone);
    if (clock === undefined) {
        fail('clock', `unknown time zone: ${zone}`);
        return;
    }
    let localTime = clock;

    let canvas = new Canvas();
    if (process.stdin.isTTY) process.stdin.setRawMode(true);

    let faceHeight = 0;
    let face: Uint8Array = new Uint8Array(0);
    let numbers: { x: number; y: number; text: string }[] = [];

    /** The static face (marks, ring, numbers), drawn once per size. */
    function layout(): void {
        let digital = canvas.rows >= 5 && canvas.columns >= 8;
        faceHeight = digital ? canvas.height - CHAR_HEIGHT - 2 : canvas.height;
        let cx = canvas.width / 2, cy = faceHeight / 2;
        let r = Math.min(canvas.width, faceHeight) / 2 - 1;
        numbers = [];
        canvas.clear(BACKGROUND);
        let at = (fraction: number, radius: number): [number, number] => {
            let a = fraction * 2 * Math.PI;
            return [cx + Math.sin(a) * radius, cy - Math.cos(a) * radius];
        };

        if (r >= RADIUS.MINUTE_MARKS) {
            for (let m = 0; m < 60; m++) {
                if (m % 5 === 0) continue;
                let [x, y] = at(m / 60, r - 3);
                canvas.circle(x, y, 0.6, MINUTE_MARK, { fill: true });
            }
        }
        if (r >= RADIUS.RING) canvas.circle(cx, cy, r, RING, { thickness: Math.max(1, r / 40) });
        for (let h = 0; h < 12; h++) {
            let major = h % 3 === 0;
            if (r < RADIUS.HOUR_STROKES) {
                let [x, y] = at(h / 12, r - 1);
                if (major) canvas.setPixel(x, y, HOUR_MARK);
                continue;
            }
            let outer = r - (r >= RADIUS.RING ? r / 20 + 1 : 0.5);
            let length = r * (major ? 0.16 : 0.09);
            let [x1, y1] = at(h / 12, outer - length);
            let [x2, y2] = at(h / 12, outer);
            canvas.line(x1, y1, x2, y2, HOUR_MARK, { thickness: Math.max(1, r / (major ? 25 : 40)) });
        }
        if (r >= RADIUS.NUMBERS) {
            let all = r >= RADIUS.ALL_NUMBERS;
            for (let h = 1; h <= 12; h++) {
                if (!all && h % 3 !== 0) continue;
                let text = String(h);
                let [x, y] = at(h / 12, r * 0.66);
                numbers.push({ x: Math.round(x - text.length * CHAR_WIDTH / 2), y: Math.round(y - CHAR_HEIGHT / 2), text });
            }
        }
        for (let { x, y, text } of numbers) canvas.text(x, y, text, NUMBER);
        face = canvas.getPixels(0, 0, canvas.width, faceHeight);
    }

    function draw(): void {
        let now = new Date();
        canvas.putPixels(0, 0, canvas.width, face);
        let cx = canvas.width / 2, cy = faceHeight / 2;
        let r = Math.min(canvas.width, faceHeight) / 2 - 1;
        let time = localTime(now);
        if (r >= RADIUS.HANDS) {
            let minutes = time.minute + time.second / 60;
            let hours = (time.hour % 12) + minutes / 60;
            let hand = (fraction: number, length: number, thickness: number, color: number, tail = 0): void => {
                let a = fraction * 2 * Math.PI, sx = Math.sin(a), sy = -Math.cos(a);
                canvas.line(cx - sx * tail, cy - sy * tail, cx + sx * length, cy + sy * length, color, { thickness });
            };
            hand(hours / 12, r * 0.5, Math.max(1, r / 11), HAND);
            hand(minutes / 60, r * 0.8, Math.max(1, r / 16), HAND);
            hand(time.second / 60, r * 0.9, Math.max(1, r / 50), SECOND_HAND, r * 0.15);
            if (r >= RADIUS.CENTRE) canvas.circle(cx, cy, Math.max(1, r / 14), SECOND_HAND, { fill: true });
        }
        if (faceHeight < canvas.height) {
            let pad = (n: number): string => String(n).padStart(2, '0');
            let text = `${pad(time.hour)}:${pad(time.minute)}:${pad(time.second)}`;
            if (text.length * CHAR_WIDTH > canvas.width) text = text.slice(0, 5);
            let y = canvas.height - CHAR_HEIGHT - 1;
            canvas.rect(0, faceHeight, canvas.width, canvas.height - faceHeight, BACKGROUND, { fill: true });
            canvas.text(Math.floor((canvas.width - text.length * CHAR_WIDTH) / 2), y, text, NUMBER);
        }
        canvas.render();
    }

    /** Redraw just after each full second. */
    function schedule(): void {
        setTimeout(() => { draw(); schedule(); }, 1000 - (Date.now() % 1000) + 10);
    }

    process.stdin.on('keydown', (key) => {
        if (isQuit(key)) process.exit();
        if (isSuspendKey(key)) suspend();
    });
    process.on('SIGCONT', draw);
    canvas.on('resize', () => {
        layout();
        draw();
    });

    layout();
    draw();
    schedule();
}
