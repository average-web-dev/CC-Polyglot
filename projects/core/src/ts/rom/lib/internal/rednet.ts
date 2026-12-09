// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/rednet.ts — the promise-based core of `rednet` and `rednet/promises` (M5, #70). Everything runs over
// one dgram socket per program (port REDNET_PORT, `reuseAddr`, so several programs of a computer can use rednet at
// once). Wire messages (the `data` of a datagram):
//
//   { rednet: 'msg', protocol?, message }          a message
//   { rednet: 'lookup', protocol, name? }          who hosts this protocol (and name)?
//   { rednet: 'host', protocol, name }             an answer to a lookup
//
// A message that arrives goes to the first `receive` waiting for it, else to the 'message' listeners, else into a
// queue (the last QUEUE_LIMIT messages) that `receive` reads later. The socket keeps the program alive while there are
// listeners, waiters or hosted names.

import loop from 'internal/loop';
import { GRAAL } from '/rom/lib/internal/engine';
import { EventEmitter } from '/rom/lib/internal/emitter';
import { BROADCAST, createSocket, Socket } from '/rom/lib/dgram';
import type { RemoteInfo } from '/rom/lib/dgram';
import { cfg, computerId } from '/rom/lib/internal/net';
import { resolve } from '/rom/lib/internal/lookup';
import { ERR_INVALID_ARG_TYPE } from '/rom/lib/internal/errors';
import { validateNumber, validateString } from '/rom/lib/internal/validators';

export const REDNET_PORT = 1024;
const QUEUE_LIMIT = 256;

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
    found(id: number, name: string): void;
}

class State {
    readonly socket: Socket;
    readonly emitter = new EventEmitter();
    readonly queue: Message[] = [];
    readonly waiters = new Set<Waiter>();
    readonly lookups = new Set<Lookup>();
    readonly hosted = new Map<string, Set<string>>();

    constructor() {
        this.socket = createSocket({ type: 'udp4', reuseAddr: true });
        this.socket.on('error', () => { /* a datagram that could not go out is a lost message */ });
        this.socket.on('message', (data: unknown, rinfo: RemoteInfo) => this.#receive(data, rinfo));
        this.socket.bind(REDNET_PORT);
        this.socket.unref();
    }

    /** Keep the program alive exactly while someone could still receive something. */
    refresh(): void {
        let busy = this.waiters.size > 0 || this.lookups.size > 0 || this.hosted.size > 0
            || this.emitter.listenerCount('message') > 0;
        if (busy) this.socket.ref(); else this.socket.unref();
    }

    #receive(data: unknown, rinfo: RemoteInfo): void {
        if (data === null || typeof data !== 'object') return;
        let wire = data as { rednet?: string; protocol?: unknown; name?: unknown; message?: unknown };
        let sender = Number(rinfo.address);
        let protocol = typeof wire.protocol === 'string' ? wire.protocol : undefined;
        if (wire.rednet === 'msg') {
            this.#deliver({ sender, message: wire.message, protocol, distance: rinfo.distance });
        } else if (wire.rednet === 'lookup' && protocol !== undefined) {
            let names = this.hosted.get(protocol);
            if (names === undefined) return;
            let wanted = typeof wire.name === 'string' ? wire.name : undefined;
            for (let name of names) {
                if (wanted === undefined || wanted === name) {
                    this.socket.send({ rednet: 'host', protocol, name }, rinfo.port, rinfo.address, () => { /* lost */ });
                }
            }
        } else if (wire.rednet === 'host' && protocol !== undefined && typeof wire.name === 'string') {
            for (let lookup of this.lookups) {
                if (lookup.protocol === protocol && (lookup.name === undefined || lookup.name === wire.name)) {
                    lookup.found(sender, wire.name);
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

/** One state per program: its socket and queue go with it when it ends. */
const states = new WeakMap<object, State>();
const SHARED = {};

export function state(): State {
    // GraalJS: a context per process, so one socket per process (Rhino: per program, keyed by its job context).
    let key = (GRAAL ? SHARED : loop.context() ?? SHARED) as object;
    let found = states.get(key);
    if (found === undefined) {
        found = new State();
        states.set(key, found);
    }
    return found;
}

export const events = (): EventEmitter => state().emitter;

/** Called after listeners were added or removed. */
export function refresh(): void {
    state().refresh();
}

function address(target: number | string): Promise<string> {
    if (typeof target === 'number') return Promise.resolve(String(target));
    validateString(target, 'target');
    if (/^\d+$/.test(target)) return Promise.resolve(target);
    return resolve(target).then((ids) => String(ids[0]));
}

function wire(protocol: string | undefined, message: unknown): object {
    if (protocol !== undefined) validateString(protocol, 'protocol');
    let packet: { rednet: 'msg'; protocol?: string; message: unknown } = { rednet: 'msg', message };
    if (protocol !== undefined) packet.protocol = protocol;
    return packet;
}

function sendTo(target: string, data: object): Promise<boolean> {
    let socket = state().socket;
    return new Promise((resolve) => {
        socket.send(data, REDNET_PORT, target, (error: Error | null) => resolve(error === null));
    });
}

/** Send a message to a computer (id or hostname); resolves with whether it went out (not whether it arrived). */
export function send(target: number | string, message: unknown, protocol?: string): Promise<boolean> {
    let data = wire(protocol, message);
    return address(target).then((to) => sendTo(to, data), () => false);
}

/** Send a message to every computer in range. */
export function broadcast(message: unknown, protocol?: string): Promise<boolean> {
    let data = wire(protocol, message);
    let socket = state().socket;
    socket.setBroadcast(true);
    return sendTo(BROADCAST, data);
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
        // This computer's own hosts count too (a datagram to oneself would find other programs, not this one).
        let mine = st.hosted.get(protocol);
        if (mine !== undefined && (name === undefined || mine.has(name))) lookup.found(computerId(), name ?? '');
        if (found.length > 0 && !all) return;
        st.socket.setBroadcast(true);
        let query: { rednet: 'lookup'; protocol: string; name?: string } = { rednet: 'lookup', protocol };
        if (name !== undefined) query.name = name;
        st.socket.send(query, REDNET_PORT, BROADCAST, () => { /* nobody to ask without a modem */ });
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
