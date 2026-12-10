// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate 3: three layers of stone, then bedrock; the turtle ends at the start and the chest behind holds the stone.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/excavate', ['3'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.assert(/Reached bedrock after 3 layers; back at the start\n$/.test(result.stdout), result.stdout);

export {};
