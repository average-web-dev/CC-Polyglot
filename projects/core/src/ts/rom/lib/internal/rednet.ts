// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/rednet.ts — the promise-based core of `rednet` and `rednet/promises` (M5, #70). Since 20.7 rednet
// speaks CC: Tweaked's wire format, so CraftOS computers (CC's own rednet) and ours understand each other. A message is
// a modem message
//
//   { nMessageID, nRecipient, nSender, message, sProtocol }
//
// sent on the recipient's channel (`id % MAX_ID_CHANNELS`, or CHANNEL_BROADCAST) and again on CHANNEL_REPEAT for
// repeaters, with the sender's id channel as the reply channel. We receive on CHANNEL_REPEAT alone (internal/net keeps
// it open for datagrams anyway): CC's senders copy every message there. A message counts once (by its id, remembered
// for DEDUP_SECONDS as CC does); our own ids too, so a repeater's copy does not come back.
//
// Host lookups are CC's: a broadcast of protocol "dns", { sType = "lookup", sProtocol, sHostname? }, which every host
// answers with a message to the asker, { sType = "lookup response", sProtocol, sHostname }. As in CC, they are ordinary
// messages that `receive` sees too.
//
// Messages to this computer (its id, or a broadcast) also reach the computer's other programs (event LOOPBACK); not
// CraftOS on the same computer, which a modem does not reach either. A message that arrives goes to the first `receive`
// waiting for it, else to the 'message' listeners, else into a queue (the last QUEUE_LIMIT messages) that `receive`
// reads later. The program stays alive while there are listeners, waiters or hosted names.

import system from 'system';
import loop from 'internal/loop';
import { EventEmitter } from '/rom/lib/internal/emitter';
import * as net from '/rom/lib/internal/net';
import { cfg, computerId } from '/rom/lib/internal/net';
import { resolve } from '/rom/lib/internal/lookup';
import { ERR_INVALID_ARG_TYPE } from '/rom/lib/internal/errors';
import { validateInteger, validateNumber, validateString } from '/rom/lib/internal/validators';

/** The channel of messages to every computer. */
export const CHANNEL_BROADCAST = 65535;
/** The channel repeaters listen on; every message is copied there (the datagram channel of internal/net too). */
export const CHANNEL_REPEAT = net.CHANNEL;
/** How many channels rednet reserves for computer ids: a computer's channel is its id modulo this. */
export const MAX_ID_CHANNELS = 65500;
/** The event that hands a message to the other programs of this computer. */
export const LOOPBACK = 'rednet_loopback';

const DNS_PROTOCOL = 'dns';
const LookupType = Object.freeze({ REQUEST: 'lookup', RESPONSE: 'lookup response' } as const);
const QUEUE_LIMIT = 256;
/** How long a receiver remembers a message id (seconds; CC's rednet). */
const DEDUP_SECONDS = 9.5;
/** How long a repeater remembers one (seconds; CC's repeat). */
const RELAY_SECONDS = 30;
/** CC's message ids are 1 to this. */
const MAX_MESSAGE_ID = 2147483647;

/** A message as it travels. */
export interface Wire {
    nMessageID: number;
    nRecipient: number;
    nSender: number;
    message: unknown;
    sProtocol?: string;
}

export interface Message {
    /** The sender's computer id. */
    sender: number;
    message: unknown;
    protocol: string | undefined;
    /** Blocks between the modems; null for another dimension or this computer. */
    distance: number | null;
}

export interface ReceiveOptions {
    /** Only messages of this protocol. */
    protocol?: string;
    /** Only messages of this computer. */
    from?: number;
    /** Seconds to wait; `receive` resolves with null after that. Without it, it waits for ever. */
    timeout?: number;
}

interface Waiter {
    matches(message: Message): boolean;
    done(message: Message | null): void;
}

interface Lookup {
    protocol: string;
    name: string | undefined;
    found(id: number): void;
}

/** A lookup request or response (the message of protocol "dns"). */
interface DnsMessage {
    sType?: unknown;
    sProtocol?: unknown;
    sHostname?: unknown;
}

const isId = (value: unknown): value is number => typeof value === 'number' && Number.isInteger(value) && value >= 0;

/** The message ids seen in the last `seconds`. */
class RecentIds {
    readonly #at = new Map<number, number>();

    constructor(readonly seconds: number) {}

    /** Whether the id was seen; remembers it. */
    check(id: number): boolean {
        let now = system.clock();
        for (let [old, at] of this.#at) {
            if (now - at < this.seconds && now >= at) break;
            this.#at.delete(old);
        }
        if (this.#at.has(id)) return true;
        this.#at.set(id, now);
        return false;
    }
}

/** The rednet message in a modem message (CC's checks: numeric id, sender and recipient), or undefined. */
export function parseWire(message: unknown): Wire | undefined {
    if (message === null || typeof message !== 'object') return undefined;
    let wire = message as Partial<Wire>;
    if (!isId(wire.nMessageID) || !isId(wire.nRecipient) || !isId(wire.nSender)) return undefined;
    return wire as Wire;
}

/** The channel a message to `recipient` goes out on. */
function channelOf(recipient: number): number {
    return recipient === CHANNEL_BROADCAST ? CHANNEL_BROADCAST : recipient % MAX_ID_CHANNELS;
}

class State {
    readonly emitter = new EventEmitter();
    readonly queue: Message[] = [];
    readonly waiters = new Set<Waiter>();
    readonly lookups = new Set<Lookup>();
    readonly hosted = new Map<string, Set<string>>();
    readonly seen = new RecentIds(DEDUP_SECONDS);
    readonly #handle: number;

    constructor() {
        let own = computerId();
        let accept = (message: unknown, distance: number | null) => {
            let wire = parseWire(message);
            if (wire === undefined || (wire.nRecipient !== own && wire.nRecipient !== CHANNEL_BROADCAST)) return;
            if (this.seen.check(wire.nMessageID)) return;
            this.#receive(wire, distance);
        };
        system.on('modem_message', (side: string, channel: number, _reply: number, message: unknown, distance: number | null) => {
            if (channel === CHANNEL_REPEAT && net.isOwn(side)) accept(message, net.distanceOf(side, distance));
        });
        // Emitted by another program, the listener runs as one of its listeners: the immediate makes it our own task.
        system.on(LOOPBACK, (message: unknown) => setImmediate(() => accept(message, null)));
        net.openChannel(CHANNEL_REPEAT);
        net.keepOpen(CHANNEL_REPEAT);
        this.#handle = loop.handle();
        loop.handleRef(this.#handle, false);
    }

    /** Keep the program alive exactly while someone could still receive something. */
    refresh(): void {
        let busy = this.waiters.size > 0 || this.lookups.size > 0 || this.hosted.size > 0
            || this.emitter.listenerCount('message') > 0;
        loop.handleRef(this.#handle, busy);
    }

    /** Send a message as CC's rednet does; whether a modem sent it (or it went to this computer). */
    send(recipient: number, message: unknown, protocol: string | undefined): boolean {
        let own = computerId();
        let wire: Wire = { nMessageID: Math.floor(Math.random() * MAX_MESSAGE_ID) + 1, nRecipient: recipient, nSender: own, message };
        if (protocol !== undefined) wire.sProtocol = protocol;
        this.seen.check(wire.nMessageID);
        if (recipient === own) {
            setImmediate(() => this.#receive(wire, null));
            system.emit(LOOPBACK, wire);
            return true;
        }
        if (recipient === CHANNEL_BROADCAST) system.emit(LOOPBACK, wire);
        let reply = own % MAX_ID_CHANNELS;
        let used = net.transmitRaw(channelOf(recipient), reply, wire);
        net.transmitRaw(CHANNEL_REPEAT, reply, wire);
        return used.length > 0;
    }

    #receive(wire: Wire, distance: number | null): void {
        let protocol = typeof wire.sProtocol === 'string' ? wire.sProtocol : undefined;
        if (protocol === DNS_PROTOCOL && wire.message !== null && typeof wire.message === 'object') {
            this.#lookupMessage(wire.nSender, wire.message as DnsMessage);
        }
        this.#deliver({ sender: wire.nSender, message: wire.message, protocol, distance });
    }

    #lookupMessage(sender: number, dns: DnsMessage): void {
        let protocol = dns.sProtocol;
        if (typeof protocol !== 'string') return;
        if (dns.sType === LookupType.REQUEST) {
            let names = this.hosted.get(protocol);
            if (names === undefined) return;
            let wanted = typeof dns.sHostname === 'string' ? dns.sHostname : undefined;
            for (let name of names) {
                if (wanted === undefined || wanted === name) {
                    this.send(sender, { sType: LookupType.RESPONSE, sProtocol: protocol, sHostname: name }, DNS_PROTOCOL);
                }
            }
        } else if (dns.sType === LookupType.RESPONSE && typeof dns.sHostname === 'string') {
            for (let lookup of this.lookups) {
                if (lookup.protocol === protocol && (lookup.name === undefined || lookup.name === dns.sHostname)) {
                    lookup.found(sender);
                }
            }
        }
    }

    #deliver(message: Message): void {
        for (let waiter of this.waiters) {
            if (waiter.matches(message)) {
                waiter.done(message);
                return;
            }
        }
        if (this.emitter.listenerCount('message') > 0) {
            this.emitter.emit('message', message);
            return;
        }
        this.queue.push(message);
        if (this.queue.length > QUEUE_LIMIT) this.queue.shift();
    }
}

/** One state per program (a context per process): its listeners and queue go with it when it ends. */
let shared: State | undefined;

export function state(): State {
    return shared ??= new State();
}

export const events = (): EventEmitter => state().emitter;

/** Called after listeners were added or removed. */
export function refresh(): void {
    state().refresh();
}

function address(target: number | string): Promise<number> {
    if (typeof target === 'number') {
        validateInteger(target, 'target', 0);
        return Promise.resolve(target);
    }
    validateString(target, 'target');
    if (/^\d+$/.test(target)) return Promise.resolve(Number(target));
    return resolve(target).then((ids) => ids[0]);
}

function checkProtocol(protocol: string | undefined): void {
    if (protocol !== undefined) validateString(protocol, 'protocol');
}

/** Send a message to a computer (id or hostname); resolves with whether it went out (not whether it arrived). */
export function send(target: number | string, message: unknown, protocol?: string): Promise<boolean> {
    checkProtocol(protocol);
    return address(target).then((to) => state().send(to, message, protocol), () => false);
}

/** Send a message to every computer in range (and to this computer's other programs). */
export function broadcast(message: unknown, protocol?: string): Promise<boolean> {
    checkProtocol(protocol);
    return Promise.resolve(state().send(CHANNEL_BROADCAST, message, protocol));
}

/** The next message that matches, from the queue or as it arrives; null after `timeout` seconds. */
export function receive(options: ReceiveOptions = {}): Promise<Message | null> {
    if (options === null || typeof options !== 'object') throw new ERR_INVALID_ARG_TYPE('options', 'object', options);
    if (options.protocol !== undefined) validateString(options.protocol, 'options.protocol');
    if (options.from !== undefined) validateNumber(options.from, 'options.from', 0);
    if (options.timeout !== undefined) validateNumber(options.timeout, 'options.timeout', 0);
    let st = state();
    let matches = (message: Message) => (options.protocol === undefined || message.protocol === options.protocol)
        && (options.from === undefined || message.sender === options.from);
    let queued = st.queue.findIndex(matches);
    if (queued >= 0) return Promise.resolve(st.queue.splice(queued, 1)[0]);
    return new Promise((resolve) => {
        let timer: ReturnType<typeof setTimeout> | undefined;
        let waiter: Waiter = {
            matches,
            done(message) {
                if (timer !== undefined) clearTimeout(timer);
                st.waiters.delete(waiter);
                st.refresh();
                resolve(message);
            },
        };
        if (options.timeout !== undefined) timer = setTimeout(() => waiter.done(null), options.timeout * 1000);
        st.waiters.add(waiter);
        st.refresh();
    });
}

/** Answer lookups for `protocol` as `name`. */
export function host(protocol: string, name: string): void {
    validateString(protocol, 'protocol');
    validateString(name, 'name');
    let st = state();
    let names = st.hosted.get(protocol);
    if (names === undefined) st.hosted.set(protocol, names = new Set());
    names.add(name);
    st.refresh();
}

/** Stop answering for `name` (every name of the protocol without one). */
export function unhost(protocol: string, name?: string): void {
    validateString(protocol, 'protocol');
    let st = state();
    if (name === undefined) {
        st.hosted.delete(protocol);
    } else {
        let names = st.hosted.get(protocol);
        names?.delete(name);
        if (names?.size === 0) st.hosted.delete(protocol);
    }
    st.refresh();
}

/** `all`: wait for the whole timeout and collect every host; else the first answer ends it. */
function lookupOnce(protocol: string, name: string | undefined, all: boolean, timeout: number): Promise<number[]> {
    let st = state();
    return new Promise((resolve) => {
        let found: number[] = [];
        let timer: ReturnType<typeof setTimeout>;
        let lookup: Lookup = {
            protocol, name,
            found(id) {
                if (!found.includes(id)) found.push(id);
                if (!all) finish();
            },
        };
        let finish = () => {
            clearTimeout(timer);
            st.lookups.delete(lookup);
            st.refresh();
            resolve(found);
        };
        st.lookups.add(lookup);
        st.refresh();
        timer = setTimeout(finish, timeout * 1000);
        // This program's own hosts count first, as in CC; the request reaches the computer's other programs.
        let mine = st.hosted.get(protocol);
        if (mine !== undefined && (name === undefined || mine.has(name))) lookup.found(computerId());
        if (found.length > 0 && !all) return;
        let request: DnsMessage = { sType: LookupType.REQUEST, sProtocol: protocol };
        if (name !== undefined) request.sHostname = name;
        st.send(CHANNEL_BROADCAST, request, DNS_PROTOCOL);
    });
}

/**
 * The computers that host `protocol`: with a `name`, the first one that answers as that name (undefined if none does);
 * without, the ids of all of them (waits for the whole timeout).
 */
export function lookup(protocol: string, name: string, options?: { timeout?: number }): Promise<number | undefined>;
export function lookup(protocol: string, name?: undefined, options?: { timeout?: number }): Promise<number[]>;
export function lookup(protocol: string, name?: string, options: { timeout?: number } = {}): Promise<number | number[] | undefined> {
    validateString(protocol, 'protocol');
    if (name !== undefined) validateString(name, 'name');
    let timeout = options.timeout ?? (cfg.get('timeout') as number);
    validateNumber(timeout, 'options.timeout', 0);
    return lookupOnce(protocol, name, name === undefined, timeout).then((ids) => name === undefined ? ids.sort((a, b) => a - b) : ids[0]);
}

/**
 * Pass rednet messages on, as CC's `repeat` does: a message heard on CHANNEL_REPEAT for the first time is sent again on
 * CHANNEL_REPEAT and on its recipient's channel, on every modem (also the one it came from). Returns the function that
 * stops it; the caller holds the job open (internal/net's `relay` does).
 */
export function relay(): () => void {
    let seen = new RecentIds(RELAY_SECONDS);
    net.openChannel(CHANNEL_REPEAT);
    let onModem = (side: string, channel: number, reply: number, message: unknown) => {
        if (channel !== CHANNEL_REPEAT || !net.isOwn(side) || message === null || typeof message !== 'object') return;
        let wire = message as Partial<Wire>;
        // CC's repeat asks for no sender.
        if (!isId(wire.nMessageID) || !isId(wire.nRecipient) || seen.check(wire.nMessageID)) return;
        net.transmitRaw(CHANNEL_REPEAT, reply, message);
        net.transmitRaw(channelOf(wire.nRecipient), reply, message);
    };
    system.on('modem_message', onModem);
    let stopKeeping = net.keepOpen(CHANNEL_REPEAT);
    return () => {
        system.off('modem_message', onModem);
        stopKeeping();
    };
}
