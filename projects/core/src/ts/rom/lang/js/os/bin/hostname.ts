// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// hostname [name] — print the computer's hostname, or store a new one in /etc/hostname (other computers find it by
// that name, see `dns`). Exit codes: 0 done, 1 failed, 2 wrong usage.

import { hostname, isValidHostname, setHostname } from '/rom/lang/js/lib/internal/hostname';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'hostname',
    description: 'Print the computer\'s hostname, or store a new one in /etc/hostname (other computers find it by that '
        + 'name, see `dns`).',
    positionals: [{ name: 'name', description: 'The new hostname (letters, digits, . _ -)', complete: () => [] }],
    examples: ['hostname', 'hostname gate'],
});

export function main(argv: string[]): void {
    let name = command.parse(argv).positionals.name;
    if (name === undefined) {
        console.log(hostname());
        return;
    }
    if (!isValidHostname(name)) return fail('hostname', `${name}: invalid hostname (letters, digits, . _ -)`);
    try {
        setHostname(name);
    } catch (error: any) {
        fail('hostname', error?.message ?? String(error));
    }
}
