// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `dns` and `dns/promises` — Node's dns for a network of computers (ROM modules /rom/lang/js/lib/dns, /rom/lang/js/lib/dns/promises, M5):
// `lookup` turns a hostname into a computer id. See /rom/lang/js/lib/dns.ts.

declare module "dns" {
    interface LookupAddress {
        /** The computer's id, as a string. */
        address: string;
        /** Always 0: there are no IP families. */
        family: 0;
    }

    interface LookupOptions {
        /** Return every answer (waits for the whole timeout) as an array. */
        all?: boolean;
        /** Seconds to wait for the network (default `net.timeout`, 1). */
        timeout?: number;
    }

    /** Resolve a hostname: an id, `localhost`, this computer's hostname, /etc/hosts, then the network. */
    function lookup(hostname: string, options: LookupOptions & { all: true }, callback: (error: Error | null, addresses?: LookupAddress[]) => void): void;
    function lookup(hostname: string, options: LookupOptions | number | undefined, callback: (error: Error | null, address?: string, family?: number) => void): void;
    function lookup(hostname: string, callback: (error: Error | null, address?: string, family?: number) => void): void;

    /** Like `lookup`, for the ids only. */
    function resolve(hostname: string, options?: LookupOptions): Promise<number[]>;

    const promises: typeof import("dns/promises");
}

declare module "dns/promises" {
    import { LookupAddress, LookupOptions } from "dns";
    function lookup(hostname: string, options: LookupOptions & { all: true }): Promise<LookupAddress[]>;
    function lookup(hostname: string, options?: LookupOptions | number): Promise<LookupAddress>;
}

declare module "node:dns" { export * from "dns"; }
declare module "node:dns/promises" { export * from "dns/promises"; }
declare function require(id: "dns"): typeof import("dns");
declare function require(id: "node:dns"): typeof import("dns");
declare function require(id: "dns/promises"): typeof import("dns/promises");
declare function require(id: "node:dns/promises"): typeof import("dns/promises");
