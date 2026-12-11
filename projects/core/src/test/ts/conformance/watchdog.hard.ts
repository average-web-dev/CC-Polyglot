// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The first step interrupts the loop; the exit listener spins on.
process.on('exit', () => {
    for (;;) {
        // Spin.
    }
});
process.stdout.write('ready\n');
for (;;) {
    // Spin.
}

export {};
