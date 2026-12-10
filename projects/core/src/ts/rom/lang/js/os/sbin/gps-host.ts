// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// gps-host — the program of the service `gps-host` (unit /rom/services/gps-host.json): answers GPS requests with the
// position in the config key `gps.position` ([x, y, z] of this computer's modem; set with `gps host x y z`).
// Exit codes: 0 stopped, 1 no position.

import { cfg, serve } from '/rom/lang/js/lib/internal/gps';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'gps-host',
    description: 'The program of the service gps-host: answer GPS requests with the position in gps.position '
        + '(set with `gps host x y z`). Run it with `systemctl start gps-host`.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    let position = cfg.get('position') as number[];
    if (position.length !== 3) return fail('gps-host', 'no position (gps host <x> <y> <z>, or config set gps.position)');
    serve(position as [number, number, number]);
    console.log(`serving position ${position.join(' ')}`);
}
