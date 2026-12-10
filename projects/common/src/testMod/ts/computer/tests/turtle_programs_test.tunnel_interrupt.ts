// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A tunnel that is stopped (Ctrl+C as a signal) ends and leaves the turtle where it is.
import systemPromises from 'system/promises';
import { spawn } from 'child_process';

let child = spawn('/rom/lang/js/bin/turtle/tunnel', ['10'], { stdio: 'pipe' });
await systemPromises.sleep(40);
test.assert(child.exitCode === null && child.signalCode === null, 'the tunnel is still being dug');
child.kill('SIGINT');
for (let ticks = 0; ticks < 200 && child.signalCode === null; ticks++) await systemPromises.sleep(1);
test.eq('SIGINT', child.signalCode, 'the program ended by the signal');

export {};
