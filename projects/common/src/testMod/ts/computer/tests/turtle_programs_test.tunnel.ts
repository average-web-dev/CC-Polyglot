// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel: 6 blocks of 1 × 2 through stone (the turtle holds a diamond pickaxe).
import { spawnSync } from 'child_process';

// Found by name on a turtle's PATH (as the OS sets it).
process.env.PATH = '/rom/lang/js/bin/turtle:/rom/lang/js/os/bin:/rom/lang/js/bin';
let result = spawnSync('tunnel', ['6'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq('Dug 6 blocks\n', result.stdout);

export {};
