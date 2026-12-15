// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate 3 with a shulker box in the inventory (#86): the turtle plugs it in as a module, digs into it and empties
// it into the chest at the end.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/bin/turtle/excavate', ['3'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.assert(/Reached bedrock after 3 layers; back at the start\n$/.test(result.stdout), result.stdout);

export {};
