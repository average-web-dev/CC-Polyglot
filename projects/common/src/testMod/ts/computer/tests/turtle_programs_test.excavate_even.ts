// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate 2 (even) over several layers with a bedrock block in the third.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/excavate', ['2'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq('Reached bedrock after 2 layers; back at the start\n', result.stdout.split('\n').slice(-2).join('\n'));

export {};
