// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/gps.ts — the satellite-less GPS (M5, #70): hosts with a known position answer a broadcast on port
// GPS_PORT; the client measures how far away each answer came from (the distance the modem reports) and calculates
// where it is. Datagrams of GPS never pass a repeater (ttl 0): they would change the distance. Four hosts that do not
// lie in a plane (three if the client is not mirrored by the plane they define: the fourth chooses) give an exact fix.
// A modem reports distances from the device it belongs to: a modem block from the block it is attached to (the
// computer), a turtle's or pocket computer's modem from the turtle or the player. So a host's position is its
// computer's, and `locate` finds the computer (turtle, player), not the modem block.

import config from 'config';
import { Point } from '/rom/lang/js/lib/geometry';
import { BROADCAST, createSocket } from '/rom/lang/js/lib/dgram';
import type { RemoteInfo } from '/rom/lang/js/lib/dgram';

export const GPS_PORT = 65534;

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

/** Ask the hosts around for a position (see `locate` of gps/promises). */
export function locate(timeout?: number): Promise<LocateResult> {
    let seconds = timeout ?? (cfg.get('timeout') as number);
    return new Promise((resolve) => {
        let socket = createSocket('udp4');
        let fixes: Fix[] = [];
        let timer: ReturnType<typeof setTimeout> | undefined;
        let finish = () => {
            if (timer !== undefined) clearTimeout(timer);
            socket.close();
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
        socket.on('error', finish);
        socket.on('message', (msg: any, rinfo: RemoteInfo) => {
            if (msg === null || typeof msg !== 'object' || msg.gps !== 'position' || rinfo.distance === null) return;
            let p: V = [msg.x, msg.y, msg.z];
            if (p.some((n) => typeof n !== 'number' || !Number.isFinite(n))) return;
            if (fixes.some((fix) => same(fix.p, p))) return;
            fixes.push({ p, d: rinfo.distance });
            let candidates = solve(fixes);
            if (candidates !== undefined && candidates.length === 1) finish();
        });
        socket.setTTL(0);
        socket.setBroadcast(true);
        socket.bind(0, () => {
            socket.send({ gps: 'locate' }, GPS_PORT, BROADCAST, (error: Error | null) => {
                if (error !== null) finish();
            });
        });
        timer = setTimeout(finish, seconds * 1000);
    });
}

/** Answer position requests as a host at `position` (keeps the program alive). */
export function serve(position: readonly [number, number, number]): () => void {
    let socket = createSocket('udp4');
    socket.on('error', () => { /* an answer nobody can receive */ });
    socket.on('message', (msg: any, rinfo: RemoteInfo) => {
        if (msg === null || typeof msg !== 'object' || msg.gps !== 'locate') return;
        socket.send({ gps: 'position', x: position[0], y: position[1], z: position[2] }, rinfo.port, rinfo.address,
            () => { /* lost */ });
    });
    socket.setTTL(0);
    socket.bind(GPS_PORT);
    return () => socket.close();
}
