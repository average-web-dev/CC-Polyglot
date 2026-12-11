// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

process.stdout.write('ready\n');
let keep: unknown[] = [];
for (;;) {
    keep.push(new Array(1000));
    if (keep.length > 10000) keep = [];
}

export {};
