// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

setTimeout(() => {
    process.stdout.write('tick\n');
    process.exitCode = 4;
}, 50);

export {};
