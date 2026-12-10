// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `dgram` — Node's datagram sockets over modems (ROM module /rom/lang/js/lib/dgram, M5): the address is a computer's id, the port
// is independent of the modem channels. See /rom/lang/js/lib/dgram.ts.
//
// Trust: the sender's address and the datagram ids are plain numbers anyone on the network can forge; `rinfo.address`
// proves nothing. Do not use the network for secrets or for anything that must be authentic.

declare module "dgram" {
    import { EventEmitter } from "events";

    /** The address that reaches every computer (the sending socket needs `setBroadcast(true)`). */
    const BROADCAST: "broadcast";

    /** Where a datagram came from. */
    interface RemoteInfo {
        /** The sender's computer id, as a string. */
        address: string;
        /** Always `'computer'`. */
        family: string;
        port: number;
        /** The size of the message: its length for strings and binary data, else of its JSON. */
        size: number;
        /** Blocks between the sender's modem and the receiving one; null for another dimension, a wired modem or this computer. */
        distance: number | null;
        /** Whether it was sent to every computer (`BROADCAST`). */
        broadcast: boolean;
    }

    interface SocketOptions {
        /** Ignored (`'udp4'` by convention). */
        type?: string;
        /** Several sockets of this computer may bind the same port; each gets the datagrams. */
        reuseAddr?: boolean;
        signal?: AbortSignal;
    }

    /** What `send` accepts as `address`: a computer id, a hostname (see `dns`) or `BROADCAST`. */
    type Address = string | number;

    class Socket extends EventEmitter {
        constructor(options?: SocketOptions);
        /** 'message' (message, rinfo), 'listening', 'close', 'error'. */
        on(event: "message", listener: (message: any, rinfo: RemoteInfo) => void): this;
        on(event: "listening" | "close", listener: () => void): this;
        on(event: "error", listener: (error: Error) => void): this;
        on(event: string | symbol, listener: (...args: any[]) => void): this;
        once(event: "message", listener: (message: any, rinfo: RemoteInfo) => void): this;
        once(event: "listening" | "close", listener: () => void): this;
        once(event: "error", listener: (error: Error) => void): this;
        once(event: string | symbol, listener: (...args: any[]) => void): this;
        /** Receive datagrams for `port` (0 or none: a free port ≥ 49152); 'listening' follows. */
        bind(port?: number, callback?: () => void): this;
        bind(port: number, address: string, callback?: () => void): this;
        bind(options: { port?: number }, callback?: () => void): this;
        /**
         * Send a message — any plain value: string, number, array, object, `Uint8Array` — to `port` of a computer
         * (default: this one). An unbound socket binds a free port first. `callback(error, bytes)` runs once it is out.
         * The message must be structured-cloneable (as for `structuredClone`; no functions): otherwise nothing is sent
         * and the error is a `DataCloneError`.
         */
        send(message: unknown, port: number, address?: Address, callback?: (error: Error | null, bytes?: number) => void): void;
        send(message: unknown, port: number, callback?: (error: Error | null, bytes?: number) => void): void;
        send(message: string | ArrayBufferView, offset: number, length: number, port: number, address?: Address, callback?: (error: Error | null, bytes?: number) => void): void;
        address(): { address: string; family: string; port: number };
        close(callback?: () => void): this;
        /** Allow sending to `BROADCAST`. */
        setBroadcast(flag: boolean): void;
        /** How many repeaters may pass the socket's datagrams on (default 8; 0: only modems in range). */
        setTTL(ttl: number): number;
        /** A bound socket keeps the program alive (default); `unref()` lets the program end. */
        ref(): this;
        unref(): this;
        hasRef(): boolean;
    }

    function createSocket(type: string | SocketOptions, callback?: (message: any, rinfo: RemoteInfo) => void): Socket;
}

declare function require(id: "dgram"): typeof import("dgram");
declare function require(id: "node:dgram"): typeof import("dgram");
declare module "node:dgram" { export * from "dgram"; }

interface CustomEventMap {
    /** A datagram between sockets of one computer (`dgram` internal). */
    net_loopback: [packet: unknown, origin: number];
}
