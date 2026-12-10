// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate 3 (odd: every layer ends in the far corner) with a bedrock block in the third layer: the turtle walks home
// through the finished layer above, not through blocks it has not dug.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/excavate', ['3'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq('Reached bedrock after 2 layers; back at the start\n', result.stdout.split('\n').slice(-2).join('\n'));

export {};
