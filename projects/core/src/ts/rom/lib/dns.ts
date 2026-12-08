// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/dns.ts — Node's `dns` for a network of computers (M5, #70): `lookup(hostname)` finds a computer's id.
//
// A name is looked up in this order: a computer id (`'12'` is `12`), `localhost` and this computer's own hostname, the
// static table /etc/hosts (`<id> <name> [alias…]`), and the network: the name goes out as a broadcast on port 53 and the
// computer that has the hostname answers (the OS answers for every computer; `net.timeout`, 1 second, bounds the wait).
// `hostname` / `os.hostname()` is /etc/hostname, else the label, else `computer-<id>`.
//
//   dns.lookup('lab-door', (err, address) => …)     // address: '12'
//   const { address } = await dns.promises.lookup('lab-door')      // also require('dns/promises')
//
// Options: `{ all: true }` collects every answer (waits for the whole timeout) and returns an array; `{ timeout }`
// (seconds) replaces `net.timeout`. `family` is 0: there are no IP families.

import { normalize, resolve, result } from '/rom/lib/internal/lookup';
import type { LookupAddress, LookupOptions } from '/rom/lib/internal/lookup';
import { validateFunction } from '/rom/lib/internal/validators';

export { resolve };
export type { LookupAddress, LookupOptions };

export function lookup(
    hostname: string, options: LookupOptions | number | undefined,
    callback: (error: Error | null, address?: string | LookupAddress[], family?: number) => void,
): void;
export function lookup(
    hostname: string, callback: (error: Error | null, address?: string | LookupAddress[], family?: number) => void,
): void;
export function lookup(hostname: string, ...args: unknown[]): void {
    let callback = args[args.length - 1];
    validateFunction(callback, 'callback');
    let options = normalize(args.length > 1 ? args[0] : undefined);
    // The callback runs from setImmediate, not in the promise reaction, so that it may call blocking APIs.
    resolve(hostname, options).then((ids) => setImmediate(() => {
        if (options.all === true) callback(null, ids.map(result));
        else callback(null, String(ids[0]), 0);
    }), (error: Error) => setImmediate(() => callback(error)));
}

// dns.promises, loaded on first use (dns/promises imports this module): a getter on the exports object.
export declare const promises: typeof import('dns/promises');
Object.defineProperty(exports, 'promises', {
    get: function () { return require('/rom/lib/dns/promises'); },
    enumerable: true, configurable: true,
});

