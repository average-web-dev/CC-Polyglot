// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `rednet` and `rednet/promises` — message-style networking over `dgram` (ROM modules /rom/lib/rednet,
// /rom/lib/rednet/promises, M5). Not wire-compatible with CC: Tweaked.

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

    /** Send a message to a computer (id or hostname). Returns whether it went out, not whether it arrived. */
    function send(target: number | string, message: unknown, protocol?: string): boolean;
    /** Send a message to every computer in range (and to this computer's other programs). */
    function broadcast(message: unknown, protocol?: string): boolean;
    /** The next message (blocking): from the queue, or as it arrives; null after `timeout`. */
    function receive(options?: ReceiveOptions): Message | null;
    /** Call `listener` for every message that nobody is `receive`ing; it replaces the queue. */
    function on(event: "message", listener: (message: Message) => void): typeof import("rednet");
    function off(event: "message", listener: (message: Message) => void): typeof import("rednet");
    /** Answer lookups for `protocol` as `name` (keeps the program alive). */
    function host(protocol: string, name: string): void;
    function unhost(protocol: string, name?: string): void;
    /** Find who hosts `protocol` as `name` (the first answer, or undefined), or everybody that hosts it (an array). */
    function lookup(protocol: string, name: string, options?: { timeout?: number }): number | undefined;
    function lookup(protocol: string, name?: undefined, options?: { timeout?: number }): number[];
}

declare module "rednet/promises" {
    import { Message, ReceiveOptions } from "rednet";
    function send(target: number | string, message: unknown, protocol?: string): Promise<boolean>;
    function broadcast(message: unknown, protocol?: string): Promise<boolean>;
    function receive(options?: ReceiveOptions): Promise<Message | null>;
    function lookup(protocol: string, name: string, options?: { timeout?: number }): Promise<number | undefined>;
    function lookup(protocol: string, name?: undefined, options?: { timeout?: number }): Promise<number[]>;
    function host(protocol: string, name: string): void;
    function unhost(protocol: string, name?: string): void;
}

declare function require(id: "rednet"): typeof import("rednet");
declare function require(id: "rednet/promises"): typeof import("rednet/promises");
