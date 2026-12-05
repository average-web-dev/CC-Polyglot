// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel: 6 blocks of 1 × 2 through stone (the turtle holds a diamond pickaxe).
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/bin/turtle/tunnel', ['6'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq('Dug 6 blocks\n', result.stdout);

export {};
