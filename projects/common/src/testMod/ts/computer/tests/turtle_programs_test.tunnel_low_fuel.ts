// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel stops when the fuel is gone (energy for two moves, no fuel items to burn).
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/tunnel', ['6'], { stdio: 'pipe' });
test.eq(1, result.status);
test.eq('tunnel: out of fuel after 2 of 6 blocks\n', result.stderr);

export {};
