// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// gps locate [-t seconds] | host [x y z] | unhost — positions through modems (see the `gps` module).
//
//   gps locate     print where this computer (turtle, pocket computer) is: `x y z`
//   gps host       make this computer a GPS host: with coordinates they are stored in `gps.position` (the position of
//                  the computer, not of its modem block: a modem block measures distances from the block it is
//                  attached to); without, it locates itself from other hosts first. Enables and starts the service
//                  `gps-host` (it also starts at boot).
//   gps unhost     stop the service and disable it
//
// Exit codes: 0 done, 1 failed (no position found, no service), 2 wrong usage.

import service from 'service';
import servicePromises from 'service/promises';
import { cfg, locate } from '/rom/lib/internal/gps';
import { defineCommand } from 'util';
import { fail } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'gps',
    description: 'Positions through modems: find this computer\'s position from GPS hosts in range, or be a host.',
    subcommands: {
        locate: defineCommand({
            description: 'Print where this computer (turtle, pocket computer) is: `x y z`',
            options: { timeout: { short: 't', type: 'number', min: 0, placeholder: 'seconds', description: 'How long to wait for answers' } },
        }),
        host: defineCommand({
            description: 'Be a GPS host (the service gps-host, also started at boot) at these coordinates of the computer, '
                + 'not of its modem block, which measures distances from the computer it is attached to (stored in '
                + 'gps.position); without them, locate them from other hosts first',
            positionals: [{ name: 'x', type: 'number' }, { name: 'y', type: 'number' }, { name: 'z', type: 'number' }],
        }),
        unhost: defineCommand({ description: 'Stop and disable the service gps-host' }),
    },
    examples: ['gps locate', 'gps host 120 64 -30'],
});

const REASONS = {
    'no-answer': 'no answer (the hosts must be in range of the modem)',
    collinear: 'the hosts lie on one line',
    ambiguous: 'ambiguous position (a fourth host out of the plane of the others is needed)',
    inconsistent: 'the distances do not fit the hosts\' positions (a host must announce its computer\'s position, '
        + 'not its modem block\'s)',
} as const;

async function find(timeout?: number): Promise<number[] | undefined> {
    let result = await locate(timeout);
    if (result.point === null) {
        fail('gps', REASONS[result.reason ?? 'no-answer']);
        return undefined;
    }
    return result.point.toArray();
}

export async function main(argv: string[]): Promise<void> {
    let sub = command.parse(argv).subcommand;
    if (sub === undefined) return command.fail('missing command (locate, host or unhost)');
    switch (sub.name) {
        case 'locate': {
            let position = await find(sub.args.get('timeout') as number | undefined);
            if (position !== undefined) console.log(position.join(' '));
            return;
        }
        case 'host': {
            let { x, y, z } = sub.args.positionals as { x?: number; y?: number; z?: number };
            let position: number[] | undefined;
            if (x !== undefined && y !== undefined && z !== undefined) {
                position = [x, y, z];
            } else if (x === undefined) {
                position = await find();
                if (position === undefined) return;
            } else {
                return command.fail('host: expected three coordinates');
            }
            let at = position;
            let hosted = await settle(() => {
                cfg.set('position', at);
                service.enable('gps-host');
                // Inside async code: the promise form, which does not block the process.
                return servicePromises.restart('gps-host');
            });
            if (hosted !== undefined) return fail('gps', hosted);
            console.log(`hosting position ${position.join(' ')}`);
            return;
        }
        case 'unhost':
            let stopped = await settle(() => {
                service.disable('gps-host');
                return servicePromises.stop('gps-host');
            });
            if (stopped !== undefined) return fail('gps', stopped);
            return;
    }
}

/**
 * Run `work`; the promise of its error message, or of undefined. Not a try / catch around an await: Rhino loses the
 * catch binding in the generator Babel makes of `async` code.
 */
function settle(work: () => Promise<unknown>): Promise<string | undefined> {
    let message = (error: any) => String(error?.message ?? error);
    try {
        return work().then(() => undefined, message);
    } catch (error) {
        return Promise.resolve(message(error));
    }
}
