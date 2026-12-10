// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel -t: a torch every 6 blocks, behind the turtle.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/tunnel', ['8', '-t'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq(0, spawnSync('/rom/lang/js/bin/turtle/tunnel', ['--torches', '1'], { stdio: 'pipe' }).status, 'the long option works too');

export {};
