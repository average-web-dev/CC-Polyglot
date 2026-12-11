// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Plain JavaScript, checked with checkJs.
import fs from 'fs';
import system from 'system';

export function main() {
    let names = fs.readdirSync('/');
    system.sleep(names.length);
    // @ts-expect-error sleep takes ticks
    system.sleep('one');
}
