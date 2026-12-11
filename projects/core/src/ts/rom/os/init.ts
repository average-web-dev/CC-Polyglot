// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/os/init.ts — what the root process (pid 0) runs first (Phase 19.6). The firmware (Java) picked what the computer
// boots and started it as pid 0; the JS runtime runs this module before it, as children run /rom/os/process.ts:
//   1. the Node-style globals `process` and `console` (and with them the computer's TTY);
//   2. the module paths;
//   3. the program the firmware started: the JS OS (/rom/os/index.ts) when that is this module, else a boot entry
//      (a /boot.js on the computer or a disk), which so finds the same globals.

// Must come first: loading `process` takes over the screen (the computer's TTY, see /rom/lib/internal/tty.ts).
import '/rom/lib/internal/globals';
import kernel from 'internal/kernel';
import system from 'system';

const INIT = '/rom/os/init.js';
const OS = '/rom/os/index.js';

require.paths = ['/rom/lib', '/rom/bin'];

// No clearing of the screen: the computer starts with a blank one, and the firmware may have left a notice on it.
const program = kernel.startInfo()?.program ?? INIT;
if (program === INIT) {
    console.log('CC: Polyglot');
    console.log(`Computer ${system.getComputerID()}`);
    console.log('');
}

try {
    await import(program === INIT ? OS : program);
} catch (e: unknown) {
    console.error(`init: failed to boot '${program}'`);
    console.error((e as { message?: unknown } | null)?.message ?? String(e));
}
