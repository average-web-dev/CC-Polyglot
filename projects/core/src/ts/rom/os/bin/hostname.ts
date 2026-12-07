// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// hostname [name] — print the computer's hostname, or store a new one in /etc/hostname (other computers find it by
// that name, see `dns`). Exit codes: 0 done, 1 failed, 2 wrong usage.

import { hostname, isValidHostname, setHostname } from '/rom/lib/internal/hostname';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: hostname [name]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    if (args.length > 1) return usageError(USAGE, 'too many arguments', 'hostname');
    if (args.length === 0) {
        console.log(hostname());
        return;
    }
    if (!isValidHostname(args[0])) return fail('hostname', `${args[0]}: invalid hostname (letters, digits, . _ -)`);
    try {
        setHostname(args[0]);
    } catch (error: any) {
        fail('hostname', error?.message ?? String(error));
    }
}
