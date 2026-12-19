// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/net.ts — the datagram layer under `dgram` and `dns` (M5, #70), and the modem helpers `rednet` and
// `gps` use for CC: Tweaked's wire format (20.7).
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
// peripherals, and delivers their messages too; theirs are not ours). `net.modems` (config) narrows them to some device
// ids. A distance is only reported for wireless modems: a wired network reports the length of the cable path.
//
// Trust: there is no authentication. `src` and `id` are plain numbers anyone on the network can forge, so datagrams
// prove nothing about who sent them, and forged ids can make receivers drop real datagrams as copies. Treat the network
// as a shared bus; do not use it for anything that must be secret or authentic.

import system from 'system';
import peripheral from 'peripheral';
import config from 'config';
import loop from 'internal/loop';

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
/** The kinds of hostname messages on DNS_PORT (`{ dns: kind, name }`). */
export const DnsMessage = Object.freeze({ QUERY: 'q', ANSWER: 'a' } as const);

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
    /**
     * Blocks between the sender's modem and ours; null: another dimension, a wired modem (the cable's length is no
     * distance), or a datagram of this computer.
     */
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

const SELECTION_CACHE_SECONDS = 1;
let selectionAt = -Infinity;
let selection: 'all' | Set<string> = 'all';

/** The modems `net.modems` selects: 'all', or a set of device ids (read from the config at most once a second). */
function selected(): 'all' | Set<string> {
    let now = system.clock();
    if (now - selectionAt >= SELECTION_CACHE_SECONDS || now < selectionAt) {
        let setting = cfg.get('modems') as 'all' | string[];
        selection = setting === 'all' ? 'all' : new Set(setting.map((entry) => peripheral.get(entry)?.id ?? entry));
        selectionAt = now;
    }
    return selection;
}

/** The ids of the modems on this computer's own sides (the ones `net.modems` selects, if it narrows them). */
export function modems(): string[] {
    let wanted = selected();
    let found: string[] = [];
    for (let side of SIDES) {
        let id = peripheral.getDeviceOn(side);
        if (id == null || found.includes(id) || !peripheral.hasType(id, 'modem')) continue;
        if (wanted === 'all' || wanted.has(id)) found.push(id);
    }
    return found;
}

/** Whether `id` is a selected modem on one of this computer's sides (messages of other modems are not ours). */
export function isOwn(id: unknown): id is string {
    if (typeof id !== 'string') return false;
    let wanted = selected();
    if (wanted !== 'all' && !wanted.has(id)) return false;
    return SIDES.some((side) => peripheral.getDeviceOn(side) === id);
}

const wirelessCache = new Map<string, boolean>();

export function isWireless(id: string): boolean {
    let known = wirelessCache.get(id);
    if (known === undefined) {
        try {
            known = peripheral.call(id, 'isWireless') === true;
        } catch {
            return false;
        }
        wirelessCache.set(id, known);
    }
    return known;
}

export interface OpenResult {
    /** The modems that have the datagram channel open. */
    ids: string[];
    /** The ones that could not open it (too many open channels, …), with the reason. */
    failed: { id: string; message: string }[];
}

/** Open a channel (the datagram channel by default) on the modems (it may have been closed since: `closeAll`). */
export function openChannel(channel: number = CHANNEL): OpenResult {
    let result: OpenResult = { ids: [], failed: [] };
    for (let id of modems()) {
        try {
            if (!peripheral.call(id, 'isOpen', channel)) peripheral.call(id, 'open', channel);
            isWireless(id);
            result.ids.push(id);
        } catch (error: any) {
            result.failed.push({ id, message: String(error?.message ?? error) });
        }
    }
    return result;
}

/** How often listeners look whether the channel is still open (seconds): a program may have closed it. */
const REOPEN_SECONDS = 5;

/** Keep a channel open while the caller listens: re-opens it now and then. Returns the function that stops that. */
export function keepOpen(channel: number = CHANNEL): () => void {
    let timer = setInterval(() => openChannel(channel), REOPEN_SECONDS * 1000);
    timer.unref();
    return () => clearInterval(timer);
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

/** Send a datagram on every modem; returns the modems used (none: nothing was sent) and those that failed to open. */
export function transmit(packet: Packet): OpenResult {
    sent.check(packet);
    let result = openChannel();
    for (let id of result.ids) {
        try {
            peripheral.call(id, 'transmit', CHANNEL, CHANNEL, packet);
        } catch {
            // The modem went away while sending.
        }
    }
    return result;
}

/** Send a modem message on every modem (no channel needs to be open for that); returns the modems used. */
export function transmitRaw(channel: number, replyChannel: number, message: unknown): string[] {
    let used: string[] = [];
    for (let id of modems()) {
        try {
            peripheral.call(id, 'transmit', channel, replyChannel, message);
            used.push(id);
        } catch {
            // The modem went away while sending.
        }
    }
    return used;
}

/** The distance a modem message came from: only a wireless modem measures one. */
export function distanceOf(side: string, distance: number | null | undefined): number | null {
    return distance !== null && distance !== undefined && isWireless(side) ? distance : null;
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
    let onModem = (side: string, channel: number, _reply: number, message: unknown, distance: number | null) => {
        let packet = parse(channel, message);
        if (packet === undefined || packet.src === own || !isOwn(side)) return;
        if (packet.dst !== BROADCAST && packet.dst !== own) return;
        if (seen.check(packet)) return;
        handler({ packet, distance: distanceOf(side, distance) }, null);
    };
    let onLoopback = (packet: Packet, origin: number) => {
        if (packet.dst !== BROADCAST && packet.dst !== own) return;
        // Deferred into the receiver's own thread: emit() listeners of other programs could not call anything.
        setImmediate(() => handler({ packet, distance: null }, origin));
    };
    system.on('modem_message', onModem);
    system.on(LOOPBACK, onLoopback);
    let stopKeeping = keepOpen();
    return () => {
        system.off('modem_message', onModem);
        system.off(LOOPBACK, onLoopback);
        stopKeeping();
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
    let onModem = (side: string, channel: number, _reply: number, message: unknown) => {
        let packet = parse(channel, message);
        if (packet === undefined || packet.src === own || packet.ttl <= 0 || !isOwn(side)) return;
        if (sent.check(packet)) return;
        transmit({ ...packet, ttl: packet.ttl - 1 });
    };
    system.on('modem_message', onModem);
    let stopKeeping = keepOpen();
    // The listeners are no work in the eyes of the event loop: a repeater holds the job open itself.
    let handle = loop.handle();
    return () => {
        system.off('modem_message', onModem);
        stopKeeping();
        loop.handleClose(handle);
    };
}
