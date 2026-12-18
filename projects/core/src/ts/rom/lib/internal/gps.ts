// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/gps.ts — the satellite-less GPS (M5, #70), in CC: Tweaked's wire format since 20.7, so CraftOS
// computers (CC's `gps`) and ours serve and locate each other: a client sends "PING" on CHANNEL_GPS (reply channel
// CHANNEL_GPS too), every host answers on the reply channel with its position, a list { x, y, z }; the client measures
// how far away each answer came from (the distance the modem reports) and calculates where it is. No repeater passes
// GPS on: it would change the distance. Four hosts that do not
// lie in a plane (three if the client is not mirrored by the plane they define: the fourth chooses) give an exact fix.
// A modem reports distances from the device it belongs to: a modem block from the block it is attached to (the
// computer), a turtle's or pocket computer's modem from the turtle or the player. So a host's position is its
// computer's, and `locate` finds the computer (turtle, player), not the modem block.

import config from 'config';
import peripheral from 'peripheral';
import system from 'system';
import loop from 'internal/loop';
import { Point } from '/rom/lib/geometry';
import * as net from '/rom/lib/internal/net';

/** The channel of GPS requests and answers. */
export const CHANNEL_GPS = 65534;
/** A client's request. */
const PING = 'PING';

export const cfg = config.define('gps', {
    timeout: {
        type: 'number', default: 2, min: 0,
        description: 'Seconds `locate` (gps/promises) waits for hosts to answer.',
    },
    position: {
        type: 'array', items: 'number', default: [],
        description: 'The coordinates [x, y, z] of this computer\'s modem, answered by the gps-host service (empty: none).',
        validate(value: unknown) {
            let list = value as number[];
            if (list.length !== 0 && (list.length !== 3 || list.some((n) => !Number.isFinite(n)))) {
                return 'must be empty or [x, y, z]';
            }
        },
    },
});

type V = [number, number, number];

interface Fix {
    p: V;
    d: number;
}

const sub = (a: V, b: V): V => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const add = (a: V, b: V): V => [a[0] + b[0], a[1] + b[1], a[2] + b[2]];
const mul = (a: V, k: number): V => [a[0] * k, a[1] * k, a[2] * k];
const dot = (a: V, b: V): number => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const cross = (a: V, b: V): V => [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]];
const length = (a: V): number => Math.sqrt(dot(a, a));
const normalize = (a: V): V => mul(a, 1 / length(a));
const round = (a: V): V => a.map((n) => Math.round(n * 100) / 100 + 0) as V;
const same = (a: V, b: V): boolean => a.every((n, i) => n === b[i]);

/** The points at distance `d` from each of three fixes: none (collinear hosts), one, or two (mirrored by their plane). */
export function trilaterate(a: Fix, b: Fix, c: Fix): V[] {
    let a2b = sub(b.p, a.p);
    let a2c = sub(c.p, a.p);
    if (length(a2b) === 0 || length(a2c) === 0 || Math.abs(dot(normalize(a2b), normalize(a2c))) > 0.999) return [];
    let d = length(a2b);
    let ex = normalize(a2b);
    let i = dot(ex, a2c);
    let ey = normalize(sub(a2c, mul(ex, i)));
    let j = dot(ey, a2c);
    let ez = cross(ex, ey);
    let x = (a.d * a.d - b.d * b.d + d * d) / (2 * d);
    let y = (a.d * a.d - c.d * c.d - x * x + (x - i) * (x - i) + j * j) / (2 * j);
    let base = add(a.p, add(mul(ex, x), mul(ey, y)));
    let zSquared = a.d * a.d - x * x - y * y;
    if (zSquared > 0) {
        let z = Math.sqrt(zSquared);
        let up = round(add(base, mul(ez, z)));
        let down = round(sub(base, mul(ez, z)));
        return same(up, down) ? [up] : [up, down];
    }
    return [round(base)];
}

/** Of two candidates, the one that fits `fix` better (both if neither does). */
function narrow(candidates: V[], fix: Fix): V[] {
    if (candidates.length < 2) return candidates;
    let error = (p: V) => Math.abs(length(sub(p, fix.p)) - fix.d);
    let [e1, e2] = [error(candidates[0]), error(candidates[1])];
    if (Math.abs(e1 - e2) < 0.01) return candidates;
    return [e1 < e2 ? candidates[0] : candidates[1]];
}

export type LocateFailure = 'no-answer' | 'collinear' | 'ambiguous' | 'inconsistent';

/** How far the answer may be off a host's distance: candidates are rounded to hundredths. */
const DISTANCE_TOLERANCE = 0.05;

export interface LocateResult {
    point: Point | null;
    /** Why there is none. */
    reason?: LocateFailure;
    /** How many hosts answered (with a distance). */
    hosts: number;
}

/**
 * Work out the position from the fixes so far: the candidates, `undefined` while more are needed, or `'inconsistent'`
 * when no point has the distances measured (a host announces a position that is not where it is, e.g. its modem
 * block's instead of its computer's).
 */
export function solve(fixes: Fix[]): V[] | 'inconsistent' | undefined {
    let candidates: V[] = [];
    // Any three fixes that do not lie on a line start it; every further fix narrows two candidates down.
    for (let a = 0; a < fixes.length && candidates.length === 0; a++) {
        for (let b = a + 1; b < fixes.length && candidates.length === 0; b++) {
            for (let c = b + 1; c < fixes.length && candidates.length === 0; c++) {
                candidates = trilaterate(fixes[a], fixes[b], fixes[c]);
            }
        }
    }
    if (candidates.length === 0) return undefined;
    for (let fix of fixes) candidates = narrow(candidates, fix);
    // Distances that do not fit together leave trilaterate the nearest point in the hosts' plane, at other distances.
    let fitting = candidates.filter((p) => fixes.every((fix) => Math.abs(length(sub(p, fix.p)) - fix.d) <= DISTANCE_TOLERANCE));
    return fitting.length > 0 ? fitting : 'inconsistent';
}

/** Open CHANNEL_GPS where it is closed; returns the modems that had it closed (to close it again afterwards). */
function openGps(): string[] {
    let opened: string[] = [];
    for (let id of net.modems()) {
        try {
            if (!peripheral.call(id, 'isOpen', CHANNEL_GPS)) {
                peripheral.call(id, 'open', CHANNEL_GPS);
                opened.push(id);
            }
        } catch {
            // No free channel, or the modem went away: it cannot hear answers.
        }
    }
    return opened;
}

/** A host's answer: a list of three finite numbers. */
function positionOf(message: unknown): V | undefined {
    if (!Array.isArray(message) || message.length !== 3) return undefined;
    if (message.some((n) => typeof n !== 'number' || !Number.isFinite(n))) return undefined;
    return message as V;
}

/** Ask the hosts around for a position (see `locate` of gps/promises). */
export function locate(timeout?: number): Promise<LocateResult> {
    let seconds = timeout ?? (cfg.get('timeout') as number);
    return new Promise((resolve) => {
        let fixes: Fix[] = [];
        let timer: ReturnType<typeof setTimeout> | undefined;
        let opened: string[] = [];
        let finished = false;
        let onModem = (side: string, channel: number, reply: number, message: unknown, distance: number | null) => {
            if (channel !== CHANNEL_GPS || reply !== CHANNEL_GPS || !net.isOwn(side)) return;
            let d = net.distanceOf(side, distance);
            let p = positionOf(message);
            if (d === null || p === undefined || fixes.some((fix) => same(fix.p, p))) return;
            fixes.push({ p, d });
            let candidates = solve(fixes);
            if (candidates !== undefined && candidates.length === 1) finish();
        };
        let finish = () => {
            if (finished) return;
            finished = true;
            if (timer !== undefined) clearTimeout(timer);
            system.off('modem_message', onModem);
            for (let id of opened) {
                try {
                    peripheral.call(id, 'close', CHANNEL_GPS);
                } catch {
                    // The modem went away.
                }
            }
            let candidates = solve(fixes);
            if (candidates === undefined) {
                resolve({ point: null, reason: fixes.length < 3 ? 'no-answer' : 'collinear', hosts: fixes.length });
            } else if (candidates === 'inconsistent') {
                resolve({ point: null, reason: 'inconsistent', hosts: fixes.length });
            } else if (candidates.length > 1) {
                resolve({ point: null, reason: 'ambiguous', hosts: fixes.length });
            } else {
                resolve({ point: new Point(...candidates[0]), hosts: fixes.length });
            }
        };
        system.on('modem_message', onModem);
        opened = openGps();
        if (net.transmitRaw(CHANNEL_GPS, CHANNEL_GPS, PING).length === 0) return finish();
        timer = setTimeout(finish, seconds * 1000);
    });
}

/** Answer position requests as a host at `position` (keeps the program alive); returns the function that stops it. */
export function serve(position: readonly [number, number, number]): () => void {
    let answer = [position[0], position[1], position[2]];
    let onModem = (side: string, channel: number, reply: number, message: unknown, distance: number | null) => {
        // As CC's host: only requests whose distance is known (a wireless modem), answered on the modem they came by.
        if (channel !== CHANNEL_GPS || message !== PING || !net.isOwn(side) || net.distanceOf(side, distance) === null) return;
        try {
            peripheral.call(side, 'transmit', reply, CHANNEL_GPS, answer);
        } catch {
            // The modem went away.
        }
    };
    system.on('modem_message', onModem);
    net.openChannel(CHANNEL_GPS);
    let stopKeeping = net.keepOpen(CHANNEL_GPS);
    let handle = loop.handle();
    return () => {
        system.off('modem_message', onModem);
        stopKeeping();
        loop.handleClose(handle);
    };
}
