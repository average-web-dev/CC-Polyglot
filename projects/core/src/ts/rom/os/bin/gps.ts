// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// gps locate [-t seconds] | host [x y z] | unhost — positions through modems (see the `gps` module).
//
//   gps locate     print where this computer's modem is: `x y z`
//   gps host       make this computer a GPS host: with coordinates they are stored in `gps.position` (the position of
//                  its modem); without, it locates itself from other hosts first. Enables and starts the service
//                  `gps-host` (it also starts at boot).
//   gps unhost     stop the service and disable it
//
// Exit codes: 0 done, 1 failed (no position found, no service), 2 wrong usage.

import service from 'service';
import { cfg, locate } from '/rom/lib/internal/gps';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';
import { unwrap } from 'async';

const USAGE = `Usage: gps locate [-t seconds]
       gps host [x y z]
       gps unhost`;

const REASONS = {
    'no-answer': 'no answer (the hosts must be in range of the modem)',
    collinear: 'the hosts lie on one line',
    ambiguous: 'ambiguous position (a fourth host out of the plane of the others is needed)',
} as const;

function find(timeout?: number): number[] | undefined {
    let result = unwrap(locate(timeout)) as Awaited<ReturnType<typeof locate>>;
    if (result.point === null) {
        fail('gps', REASONS[result.reason ?? 'no-answer']);
        return undefined;
    }
    return result.point.toArray();
}

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let [command, ...rest] = args;
    switch (command) {
        case 'locate': {
            let timeout: number | undefined;
            if (rest.length === 2 && rest[0] === '-t' && Number(rest[1]) >= 0) timeout = Number(rest[1]);
            else if (rest.length > 0) return usageError(USAGE, 'unexpected arguments', 'gps');
            let position = find(timeout);
            if (position !== undefined) console.log(position.join(' '));
            return;
        }
        case 'host': {
            let position: number[] | undefined;
            if (rest.length === 3 && rest.every((n) => n.trim() !== '' && Number.isFinite(Number(n)))) {
                position = rest.map(Number);
            } else if (rest.length === 0) {
                position = find();
                if (position === undefined) return;
            } else {
                return usageError(USAGE, 'expected three coordinates', 'gps');
            }
            try {
                cfg.set('position', position);
                service.enable('gps-host');
                service.restart('gps-host');
            } catch (error: any) {
                return fail('gps', error?.message ?? String(error));
            }
            console.log(`hosting position ${position.join(' ')}`);
            return;
        }
        case 'unhost':
            if (rest.length > 0) return usageError(USAGE, 'unexpected arguments', 'gps');
            try {
                service.disable('gps-host');
                service.stop('gps-host');
            } catch (error: any) {
                return fail('gps', error?.message ?? String(error));
            }
            return;
        default:
            return usageError(USAGE, command === undefined ? undefined : `unknown command ${command}`, 'gps');
    }
}
