// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `rednet` and `rednet/promises` — message-style networking over modems (ROM modules /rom/lib/rednet,
// /rom/lib/rednet/promises, M5), in CC: Tweaked's wire format (CraftOS computers understand it). Sending, receiving and
// lookups wait for the network, so they are in `rednet/promises`; `rednet` has the listeners and hosting.

declare module "rednet" {
    /** A received message. */
    interface Message {
        /** The sender's computer id. */
        sender: number;
        message: unknown;
        protocol: string | undefined;
        /** Blocks between the modems; null for another dimension or this computer. */
        distance: number | null;
    }

    interface ReceiveOptions {
        /** Only messages of this protocol. */
        protocol?: string;
        /** Only messages of this computer. */
        from?: number;
        /** Seconds to wait; the result is null after that. Without it, wait for ever. */
        timeout?: number;
    }

    /** The channel of messages to every computer (and the recipient of a broadcast). */
    const CHANNEL_BROADCAST: 65535;
    /** The channel repeaters listen on; every message is copied there. */
    const CHANNEL_REPEAT: 65533;
    /** How many channels are reserved for computer ids: a computer listens on its id modulo this. */
    const MAX_ID_CHANNELS: 65500;

    /** Call `listener` for every message that nobody is `receive`ing; it replaces the queue. */
    function on(event: "message", listener: (message: Message) => void): typeof import("rednet");
    function off(event: "message", listener: (message: Message) => void): typeof import("rednet");
    /** Answer lookups for `protocol` as `name` (keeps the program alive). */
    function host(protocol: string, name: string): void;
    function unhost(protocol: string, name?: string): void;
}

declare module "rednet/promises" {
    import { Message, ReceiveOptions } from "rednet";
    /** Send a message to a computer (id or hostname). Resolves to whether it went out, not whether it arrived. */
    function send(target: number | string, message: unknown, protocol?: string): Promise<boolean>;
    /** Send a message to every computer in range (and to this computer's other programs). */
    function broadcast(message: unknown, protocol?: string): Promise<boolean>;
    /** The next message: from the queue, or as it arrives; null after `timeout`. */
    function receive(options?: ReceiveOptions): Promise<Message | null>;
    /** Find who hosts `protocol` as `name` (the first answer, or undefined), or everybody that hosts it (an array). */
    function lookup(protocol: string, name: string, options?: { timeout?: number }): Promise<number | undefined>;
    function lookup(protocol: string, name?: undefined, options?: { timeout?: number }): Promise<number[]>;
    function host(protocol: string, name: string): void;
    function unhost(protocol: string, name?: string): void;
}

declare function require(id: "rednet"): typeof import("rednet");
declare function require(id: "rednet/promises"): typeof import("rednet/promises");

interface CustomEventMap {
    /** A rednet message to the other programs of this computer (`rednet` internal). */
    rednet_loopback: [message: unknown];
}
