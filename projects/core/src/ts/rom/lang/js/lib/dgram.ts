// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/dgram.ts — Node's `dgram` over modems (M5, #70). A computer's address is its id (`'3'` or `3`; a hostname
// works too, see `dns`), a port is 0–65535 and has nothing to do with the modem channels. Datagrams travel on one
// modem channel through every modem the computer uses (config `net.modems`), also through repeaters (service
// `rednet-repeat`), and are delivered once.
//
//   const socket = dgram.createSocket('udp4');
//   socket.on('message', (msg, rinfo) => console.log(rinfo.address, rinfo.port, msg));
//   socket.bind(5000);
//   socket.send('hello', 5000, '3');                 // to computer 3
//   socket.setBroadcast(true); socket.send('anyone?', 5000, dgram.BROADCAST);
//
// Differences from Node: a message is any plain value (string, number, array, object, `Uint8Array`), delivered as it was
// sent; `rinfo` has `address` (the sender's id as a string), `family` ('computer'), `port`, `size` and `distance` (blocks
// between the modems, null for another dimension, a wired modem or the same computer), `broadcast`. There are no
// IPv6/multicast/connected sockets.
// A bound socket keeps the program alive until it is closed or `unref()`ed. `setTTL(n)` is how many repeaters may pass
// the socket's datagrams on (default 8, 0: only modems in range).
// Trust: the sender's address and the datagram ids are plain numbers anyone on the network can forge; `rinfo.address`
// proves nothing. Do not use the network for secrets or for anything that must be authentic.

import loop from 'internal/loop';
import { EventEmitter } from '/rom/lang/js/lib/internal/emitter';
import * as net from '/rom/lang/js/lib/internal/net';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE, ERR_OUT_OF_RANGE } from '/rom/lang/js/lib/internal/errors';
import { validateBoolean, validateFunction, validateInteger } from '/rom/lang/js/lib/internal/validators';

/** The address that reaches every computer (needs `setBroadcast(true)` on the sending socket). */
export const BROADCAST = 'broadcast';
/** `rinfo.family`. */
const FAMILY = 'computer';
/** Ephemeral ports (for sockets that send without binding). */
const EPHEMERAL_MIN = 49152;

class DgramError extends Error {
    readonly code: string;

    constructor(code: string, message: string) {
        super(`${message} (${code})`);
        this.code = code;
    }
}

function notRunning(): Error {
    let error = new Error('Not running');
    (error as any).code = 'ERR_SOCKET_DGRAM_NOT_RUNNING';
    return error;
}

function badPort(port: unknown): Error {
    let error = new RangeError(`Port should be >= 0 and < 65536. Received ${String(port)}.`);
    (error as any).code = 'ERR_SOCKET_BAD_PORT';
    return error;
}

/** Which sockets of this computer are bound to which port. */
const bound = new Map<number, Set<Socket>>();
let nextSocketId = 0;

function sizeOf(data: unknown): number {
    if (typeof data === 'string') return data.length;
    if (ArrayBuffer.isView(data)) return data.byteLength;
    try {
        return JSON.stringify(data)?.length ?? 0;
    } catch {
        return 0;
    }
}

export interface CreateSocketOptions {
    type?: string;
    /** Several sockets may bind the same port (each gets its datagrams). */
    reuseAddr?: boolean;
    signal?: { aborted: boolean; addEventListener(type: 'abort', listener: () => void, options?: object): void };
}

export class Socket extends EventEmitter {
    readonly #id = ++nextSocketId;
    readonly #reuseAddr: boolean;
    #port: number | null = null;
    #stop: (() => void) | null = null;
    #handle: number | null = null;
    #refed = true;
    #closed = false;
    #broadcast = false;
    #ttl = net.DEFAULT_TTL;

    constructor(options: CreateSocketOptions) {
        super();
        this.#reuseAddr = options.reuseAddr === true;
        if (options.signal !== undefined) {
            let signal = options.signal;
            let abort = () => this.close();
            if (signal.aborted) abort(); else signal.addEventListener('abort', abort, { once: true });
        }
    }

    bind(...args: unknown[]): this {
        let port: unknown = undefined;
        let callback: unknown = undefined;
        if (args[0] !== null && typeof args[0] === 'object') {
            port = (args[0] as { port?: unknown }).port;
            callback = args[1];
        } else {
            port = args[0];
            callback = args.find((arg, i) => i > 0 && typeof arg === 'function');
        }
        if (callback !== undefined) {
            validateFunction(callback, 'callback');
            this.once('listening', callback as () => void);
        }
        if (this.#closed) throw notRunning();
        if (this.#port !== null) {
            let error = new Error('Socket is already bound');
            (error as any).code = 'ERR_SOCKET_ALREADY_BOUND';
            throw error;
        }
        if (port !== undefined && port !== null && !(Number.isInteger(port) && (port as number) >= 0 && (port as number) <= net.MAX_PORT)) {
            throw badPort(port);
        }
        let wanted = (port ?? 0) as number;
        try {
            this.#attach(wanted);
        } catch (error: unknown) {
            setImmediate(() => this.emit('error', error));
            return this;
        }
        this.#announce(true);
        return this;
    }

    /**
     * Open the modems' channel, then emit 'listening': not at once, as bind may be called from async code. If no modem
     * can open it, `bind` fails with 'error'; an implicit bind leaves that to the send, which reports it to its callback.
     */
    #announce(explicit: boolean): void {
        setImmediate(() => {
            if (this.#port === null) return;
            let { ids, failed } = net.openChannel();
            if (ids.length === 0 && failed.length > 0) {
                if (!explicit) return;
                this.#release();
                this.emit('error', new DgramError('ENOBUFS', `bind: ${failed[0].id}: ${failed[0].message}`));
            } else {
                this.emit('listening');
            }
        });
    }

    #attach(port: number): void {
        if (port === 0) {
            for (let tries = 0; tries < 100; tries++) {
                let candidate = EPHEMERAL_MIN + Math.floor(Math.random() * (net.MAX_PORT - EPHEMERAL_MIN + 1));
                if (!bound.has(candidate)) {
                    port = candidate;
                    break;
                }
            }
            if (port === 0) throw new DgramError('EADDRINUSE', 'bind: no free port');
        }
        let users = bound.get(port);
        if (users !== undefined && [...users].some((other) => !other.#reuseAddr || !this.#reuseAddr)) {
            throw new DgramError('EADDRINUSE', `bind: address already in use :${port}`);
        }
        if (users === undefined) bound.set(port, users = new Set());
        users.add(this);
        this.#port = port;
        this.#stop = net.listen((received, origin) => this.#receive(received, origin));
        // If the program ends while the socket is open, the engine calls this: the port is free again.
        this.#handle = loop.handle(() => this.#release());
        if (!this.#refed) loop.handleRef(this.#handle, false);
    }

    #receive({ packet, distance }: net.Received, origin: number | null): void {
        if (packet.dport !== this.#port || origin === this.#id) return;
        this.emit('message', packet.data, {
            address: String(packet.src), family: FAMILY, port: packet.sport, size: sizeOf(packet.data), distance,
            broadcast: packet.dst === net.BROADCAST,
        });
    }

    #release(): void {
        this.#stop?.();
        this.#stop = null;
        if (this.#port !== null) {
            let users = bound.get(this.#port);
            users?.delete(this);
            if (users?.size === 0) bound.delete(this.#port);
            this.#port = null;
        }
        if (this.#handle !== null) {
            let handle = this.#handle;
            this.#handle = null;
            loop.handleClose(handle);
        }
    }

    send(data: unknown, ...args: unknown[]): void {
        // (msg, port, address?, callback?) or Node's (msg, offset, length, port, address?, callback?)
        let rest = args.slice();
        let callback: ((error: Error | null, bytes?: number) => void) | undefined;
        if (typeof rest[rest.length - 1] === 'function') callback = rest.pop() as typeof callback;
        let view = ArrayBuffer.isView(data) || typeof data === 'string';
        if (view && rest.length >= 3 && typeof rest[0] === 'number' && typeof rest[1] === 'number' && typeof rest[2] === 'number') {
            let [offset, length] = rest as [number, number];
            validateInteger(offset, 'offset', 0);
            validateInteger(length, 'length', 0);
            if (typeof data === 'string') data = data.slice(offset, offset + length);
            else data = new Uint8Array((data as ArrayBufferView).buffer, (data as ArrayBufferView).byteOffset + offset, length);
            rest = rest.slice(2);
        }
        let port = rest[0];
        let address = rest[1];
        if (!Number.isInteger(port) || (port as number) < 1 || (port as number) > net.MAX_PORT) throw badPort(port);
        if (address !== undefined && typeof address !== 'string' && typeof address !== 'number') {
            throw new ERR_INVALID_ARG_TYPE('address', ['string', 'number'], address);
        }
        if (callback !== undefined) validateFunction(callback, 'callback');
        if (this.#closed) throw notRunning();

        let done = (error: Error | null, bytes?: number) => {
            if (callback !== undefined) callback(error, bytes);
            else if (error !== null) this.emit('error', error);
        };
        if (this.#port === null) {
            try {
                this.#attach(0);
            } catch (error: unknown) {
                setImmediate(() => done(error as Error));
                return;
            }
            this.#announce(false);
        }
        let sport = this.#port as number;
        let finish = (dst: number) => this.#transmit(dst, sport, port as number, data, done);
        this.#resolve(address, done, finish);
    }

    /** The computer id `address` names: numbers and broadcast at once, hostnames after a lookup. */
    #resolve(address: unknown, fail: (error: Error) => void, ready: (id: number) => void): void {
        if (address === undefined) {
            setImmediate(() => ready(net.computerId()));
        } else if (typeof address === 'number' || (typeof address === 'string' && /^\d+$/.test(address))) {
            let id = Number(address);
            if (!Number.isSafeInteger(id) || id < 0) throw new ERR_OUT_OF_RANGE('address', 'a computer id', address);
            setImmediate(() => ready(id));
        } else if (address === BROADCAST) {
            if (!this.#broadcast) {
                setImmediate(() => fail(new DgramError('EACCES', 'send: permission denied (setBroadcast(true) first)')));
            } else {
                setImmediate(() => ready(net.BROADCAST));
            }
        } else {
            (require('/rom/lang/js/lib/dns') as typeof import('/rom/lang/js/lib/dns')).lookup(address as string, (error, found) => {
                if (error !== null) fail(error);
                else ready(Number(found));
            });
        }
    }

    #transmit(dst: number, sport: number, dport: number, data: unknown, done: (error: Error | null, bytes?: number) => void): void {
        if (this.#closed) {
            done(notRunning());
            return;
        }
        // The same rules on every path: the loopback hands other programs a structured clone, so the modems get one too.
        let payload: unknown;
        try {
            payload = structuredClone(data);
        } catch (error: unknown) {
            done(error as Error);
            return;
        }
        let packet = net.makePacket(dst, sport, dport, payload, this.#ttl);
        let own = net.computerId();
        if (dst === own || dst === net.BROADCAST) net.loopback(packet, this.#id);
        if (dst !== own) {
            let { ids, failed } = net.transmit(packet);
            if (ids.length === 0) {
                done(failed.length > 0 ? new DgramError('ENOBUFS', `send: ${failed[0].id}: ${failed[0].message}`)
                    : new DgramError('ENETUNREACH', 'send: no modem'));
                return;
            }
        }
        done(null, sizeOf(data));
    }

    address(): { address: string; family: string; port: number } {
        if (this.#port === null) throw notRunning();
        return { address: String(net.computerId()), family: FAMILY, port: this.#port };
    }

    close(callback?: () => void): this {
        if (callback !== undefined) {
            validateFunction(callback, 'callback');
            this.once('close', callback);
        }
        if (this.#closed) return this;
        this.#closed = true;
        this.#release();
        setImmediate(() => this.emit('close'));
        return this;
    }

    setBroadcast(flag: boolean): void {
        validateBoolean(flag, 'flag');
        this.#broadcast = flag;
    }

    /** How many repeaters may pass the socket's datagrams on (0: none). */
    setTTL(ttl: number): number {
        validateInteger(ttl, 'ttl', 0, 255);
        this.#ttl = ttl;
        return ttl;
    }

    ref(): this {
        this.#refed = true;
        if (this.#handle !== null) loop.handleRef(this.#handle, true);
        return this;
    }

    unref(): this {
        this.#refed = false;
        if (this.#handle !== null) loop.handleRef(this.#handle, false);
        return this;
    }

    hasRef(): boolean {
        return this.#refed && this.#port !== null;
    }
}

export function createSocket(
    type: string | CreateSocketOptions, callback?: (msg: unknown, rinfo: RemoteInfo) => void,
): Socket {
    let options: CreateSocketOptions;
    if (typeof type === 'string') options = { type };
    else if (type !== null && typeof type === 'object') options = type;
    else throw new ERR_INVALID_ARG_TYPE('options', ['string', 'object'], type);
    if (options.type !== undefined && typeof options.type !== 'string') {
        throw new ERR_INVALID_ARG_VALUE('options.type', options.type);
    }
    let socket = new Socket(options);
    if (callback !== undefined) {
        validateFunction(callback, 'callback');
        socket.on('message', callback);
    }
    return socket;
}

export interface RemoteInfo {
    address: string;
    family: string;
    port: number;
    size: number;
    distance: number | null;
    /** Whether it was sent to every computer. */
    broadcast: boolean;
}

