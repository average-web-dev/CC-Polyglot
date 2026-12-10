// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/lookup.ts — the hostname lookup behind `dns` and `dns/promises` (see /rom/lang/js/lib/dns.ts).

import { BROADCAST, createSocket } from '/rom/lang/js/lib/dgram';
import * as net from '/rom/lang/js/lib/internal/net';
import { hostname, hosts } from '/rom/lang/js/lib/internal/hostname';
import { ERR_INVALID_ARG_TYPE } from '/rom/lang/js/lib/internal/errors';
import { validateNumber, validateString } from '/rom/lang/js/lib/internal/validators';

export interface LookupAddress {
    address: string;
    family: 0;
}

export interface LookupOptions {
    all?: boolean;
    timeout?: number;
}

class LookupError extends Error {
    readonly code = 'ENOTFOUND';
    readonly syscall = 'getaddrinfo';
    readonly hostname: string;

    constructor(name: string) {
        super(`getaddrinfo ENOTFOUND ${name}`);
        this.hostname = name;
    }
}

export function result(id: number): LookupAddress {
    return { address: String(id), family: 0 };
}

/** The answer without the network: an id, `localhost`, our own hostname or an /etc/hosts entry. */
function local(name: string): number | undefined {
    if (/^\d+$/.test(name)) return Number(name);
    let key = name.toLowerCase();
    if (key === 'localhost' || key === hostname().toLowerCase()) return net.computerId();
    return hosts().get(key);
}

function ask(name: string, all: boolean, seconds: number): Promise<number[]> {
    return new Promise((resolve, reject) => {
        let socket = createSocket('udp4');
        let key = name.toLowerCase();
        let found: number[] = [];
        let timer: ReturnType<typeof setTimeout>;
        let finish = () => {
            clearTimeout(timer);
            socket.close();
            if (found.length > 0) resolve(found); else reject(new LookupError(name));
        };
        socket.on('error', (error: Error) => {
            clearTimeout(timer);
            socket.close();
            reject(error);
        });
        socket.on('message', (msg: any, rinfo: { address: string }) => {
            if (msg === null || typeof msg !== 'object' || msg.dns !== net.DnsMessage.ANSWER || msg.name !== key) return;
            let id = Number(rinfo.address);
            if (!found.includes(id)) found.push(id);
            if (!all) finish();
        });
        socket.bind(0, () => {
            socket.setBroadcast(true);
            socket.send({ dns: net.DnsMessage.QUERY, name: key }, net.DNS_PORT, BROADCAST, (error: Error | null) => {
                if (error !== null) {
                    // Without a modem nobody can answer.
                    clearTimeout(timer);
                    socket.close();
                    reject(error.message.includes('ENETUNREACH') ? new LookupError(name) : error);
                }
            });
        });
        timer = setTimeout(finish, seconds * 1000);
    });
}

/** Resolve a hostname to the ids of the computers that have it (the first answer only, unless `all`). */
export function resolve(name: string, options: LookupOptions = {}): Promise<number[]> {
    validateString(name, 'hostname');
    let all = options.all === true;
    let seconds = options.timeout ?? (net.cfg.get('timeout') as number);
    validateNumber(seconds, 'options.timeout', 0);
    let id = local(name);
    if (id !== undefined) return Promise.resolve([id]);
    return ask(name, all, seconds);
}

export function normalize(options: unknown): LookupOptions {
    if (options === undefined || options === null) return {};
    if (typeof options === 'number') return {};
    if (typeof options !== 'object') throw new ERR_INVALID_ARG_TYPE('options', ['object', 'number'], options);
    return options as LookupOptions;
}

