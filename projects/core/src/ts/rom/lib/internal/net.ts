// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/net.ts — the datagram layer under `dgram`, `dns` and `rednet` (M5, #70).
//
// Datagrams travel as modem messages on one modem channel (CHANNEL) that every participant keeps open, so a repeater
// needs a single channel to carry all traffic; ports and addresses live inside the message:
//
//   { dgram: 1, src: <computer id>, dst: <computer id | BROADCAST>, sport, dport, id, ttl, data }
//
// `id` counts the sender's datagrams: (src, id) names a datagram, and everybody who sees it twice (a repeater's copy,
// two modems on one network) drops the second. `ttl` is how many more times a repeater may pass it on.
//
// Only modems on the computer's own sides send and listen (a wired network also lists the modems of other computers as
// peripherals; theirs are not ours). `net.modems` (config) narrows them to some device ids.

import system from 'system';
import peripheral from 'peripheral';
import config from 'config';

/** The modem channel of all datagram traffic. */
export const CHANNEL = 65533;
/** The destination of a broadcast. */
export const BROADCAST = -1;
/** How many repeaters a datagram may pass by default. */
export const DEFAULT_TTL = 8;
export const MAX_PORT = 65535;
/** Well-known ports: echo (`ping`) and name queries (`dns`). */
export const ECHO_PORT = 7;
export const DNS_PORT = 53;

const SIDES = ['top', 'bottom', 'left', 'right', 'front', 'back'] as const;
/** How many datagram ids a receiver remembers to drop copies. */
const SEEN_LIMIT = 512;

export const cfg = config.define('net', {
    modems: {
        type: 'any', default: 'all',
        description: "The modems networking uses: 'all', or an array of device ids (monitor_… style, e.g. 'modem_3').",
        validate(value: unknown) {
            if (value === 'all') return;
            if (!Array.isArray(value) || value.some((id) => typeof id !== 'string')) {
                return "must be 'all' or an array of device ids";
            }
        },
    },
    timeout: {
        type: 'number', default: 1, min: 0,
        description: 'Seconds a hostname lookup waits for the network to answer.',
    },
});

/** A datagram as it travels. */
export interface Packet {
    dgram: 1;
    src: number;
    dst: number;
    sport: number;
    dport: number;
    id: number;
    ttl: number;
    data: unknown;
}

export interface Received {
    packet: Packet;
    /** Blocks between the sender's modem and ours; null: another dimension, or a datagram of this computer. */
    distance: number | null;
}

export function computerId(): number {
    return system.getComputerID();
}

function isCount(value: unknown, min: number, max: number): value is number {
    return typeof value === 'number' && Number.isInteger(value) && value >= min && value <= max;
}

/** The datagram in a modem message, or undefined if it is anything else. */
export function parse(channel: number, message: unknown): Packet | undefined {
    if (channel !== CHANNEL || message === null || typeof message !== 'object') return undefined;
    let p = message as Partial<Packet>;
    if (p.dgram !== 1 || !isCount(p.src, 0, Number.MAX_SAFE_INTEGER) || !isCount(p.dport, 0, MAX_PORT)
        || !isCount(p.sport, 0, MAX_PORT) || !isCount(p.id, 0, Number.MAX_SAFE_INTEGER) || !isCount(p.ttl, 0, 255)
        || !(p.dst === BROADCAST || isCount(p.dst, 0, Number.MAX_SAFE_INTEGER))) {
        return undefined;
    }
    return p as Packet;
}

/** The ids of the modems this computer uses. */
export function modems(): string[] {
    let setting = cfg.get('modems') as 'all' | string[];
    let wanted: Set<string> | undefined;
    if (setting !== 'all') {
        wanted = new Set(setting.map((entry) => peripheral.get(entry)?.id ?? entry));
    }
    let found: string[] = [];
    for (let side of SIDES) {
        let id = peripheral.getDeviceOn(side);
        if (id == null || found.includes(id) || !peripheral.hasType(id, 'modem')) continue;
        if (wanted === undefined || wanted.has(id)) found.push(id);
    }
    return found;
}

/** Open the datagram channel on the modems, and return them. */
export function openChannel(): string[] {
    let ids = modems();
    for (let id of ids) {
        try {
            if (!peripheral.call(id, 'isOpen', CHANNEL)) peripheral.call(id, 'open', CHANNEL);
        } catch {
            // Detached meanwhile, or no channel left: the others still work.
        }
    }
    return ids;
}

class Seen {
    readonly #keys = new Set<string>();

    /** Whether the datagram was seen before; remembers it. */
    check(packet: Packet): boolean {
        let key = packet.src + ':' + packet.id;
        if (this.#keys.has(key)) return true;
        this.#keys.add(key);
        if (this.#keys.size > SEEN_LIMIT) this.#keys.delete(this.#keys.values().next().value as string);
        return false;
    }
}

/** What this computer sent, so that a repeater's copy of it coming back is not passed on again. */
const sent = new Seen();
let counter = Math.floor(Math.random() * 0x7fffffff);

export function nextId(): number {
    counter = (counter + 1) % Number.MAX_SAFE_INTEGER;
    return counter;
}

export function makePacket(dst: number, sport: number, dport: number, data: unknown, ttl: number): Packet {
    return { dgram: 1, src: computerId(), dst, sport, dport, id: nextId(), ttl, data };
}

/** Send a datagram on every modem; returns how many modems there are (0: nothing was sent). */
export function transmit(packet: Packet): number {
    sent.check(packet);
    let ids = openChannel();
    for (let id of ids) {
        try {
            peripheral.call(id, 'transmit', CHANNEL, CHANNEL, packet);
        } catch {
            // The modem went away while sending.
        }
    }
    return ids.length;
}

/** Event that hands a datagram to the listeners of this computer (a datagram to itself never uses a modem). */
export const LOOPBACK = 'net_loopback';

/**
 * Hand a datagram to the sockets of this computer: addressed to this computer, or broadcast. `origin` names the socket
 * that sent it, which does not get its own datagram back.
 */
export function loopback(packet: Packet, origin: number): void {
    system.emit(LOOPBACK, packet, origin);
}

export type Handler = (received: Received, origin: number | null) => void;

/**
 * Call `handler` for every datagram for this computer (to its id, or broadcast), also those of the computer itself
 * (loopback, with the sender's `origin`). The listeners belong to the calling thread. Returns the function that stops it.
 */
export function listen(handler: Handler): () => void {
    let seen = new Seen();
    let own = computerId();
    let onModem = (_side: string, channel: number, _reply: number, message: unknown, distance: number | null) => {
        let packet = parse(channel, message);
        if (packet === undefined || packet.src === own) return;
        if (packet.dst !== BROADCAST && packet.dst !== own) return;
        if (seen.check(packet)) return;
        handler({ packet, distance: distance ?? null }, null);
    };
    let onLoopback = (packet: Packet, origin: number) => {
        if (packet.dst !== BROADCAST && packet.dst !== own) return;
        handler({ packet, distance: null }, origin);
    };
    system.on('modem_message', onModem);
    system.on(LOOPBACK, onLoopback);
    return () => {
        system.off('modem_message', onModem);
        system.off(LOOPBACK, onLoopback);
    };
}

/**
 * Pass datagrams on, as a repeater: everything heard on a modem (not for the first time, and not our own) is sent again
 * with one hop less, on every modem, also the one it came from (a lone wireless modem extends its own range).
 * The listeners belong to the calling thread. Returns the function that stops it.
 */
export function relay(): () => void {
    let own = computerId();
    openChannel();
    let onModem = (_side: string, channel: number, _reply: number, message: unknown) => {
        let packet = parse(channel, message);
        if (packet === undefined || packet.src === own || packet.ttl <= 0) return;
        if (sent.check(packet)) return;
        transmit({ ...packet, ttl: packet.ttl - 1 });
    };
    system.on('modem_message', onModem);
    return () => system.off('modem_message', onModem);
}
