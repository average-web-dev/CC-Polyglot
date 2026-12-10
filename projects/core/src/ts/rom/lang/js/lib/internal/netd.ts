// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/netd.ts — what every computer answers on the network, started by the OS (M5): echo requests
// (port 7, `ping`) and hostname queries (port 53, `dns`). The sockets do not keep the computer's job alive.

import peripheral from 'peripheral';
import { createSocket } from '/rom/lang/js/lib/dgram';
import * as net from '/rom/lang/js/lib/internal/net';
import { hostname } from '/rom/lang/js/lib/internal/hostname';

/** Ports below this are services; a reply is never sent to one. */
const WELL_KNOWN_PORTS = 1024;

function quiet(error: Error | null): void {
    // An answer nobody can receive any more is no problem.
    void error;
}

/** Answer hostname queries and echo requests; open the datagram channel on every modem that is or gets attached. */
export function start(): void {
    let dns = createSocket('udp4');
    dns.on('error', quiet);
    dns.on('message', (msg: any, rinfo: { address: string; port: number }) => {
        if (msg === null || typeof msg !== 'object' || msg.dns !== net.DnsMessage.QUERY || typeof msg.name !== 'string') return;
        if (msg.name.toLowerCase() !== hostname().toLowerCase()) return;
        dns.send({ dns: net.DnsMessage.ANSWER, name: msg.name }, rinfo.port, rinfo.address, quiet);
    });
    dns.bind(net.DNS_PORT);
    dns.unref();

    let echo = createSocket('udp4');
    echo.on('error', quiet);
    echo.on('message', (msg: unknown, rinfo: { address: string; port: number; broadcast: boolean }) => {
        // Never answer a broadcast, or a sender on a well-known port (another echo service): two of them would
        // answer each other for ever.
        if (rinfo.broadcast || rinfo.port < WELL_KNOWN_PORTS) return;
        echo.send(msg, rinfo.port, rinfo.address, quiet);
    });
    echo.bind(net.ECHO_PORT);
    echo.unref();

    let open = () => {
        for (let { id, message } of net.openChannel().failed) console.error(`network: ${id}: ${message}`);
    };
    open();
    // The listener of the devices' emit() cannot call a modem: do it right after.
    peripheral.on('attach', () => setImmediate(open));
}
