// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel stops when no free slot is left (15 slots hold items, the 16th fills with the first cobblestone).
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/tunnel', ['5'], { stdio: 'pipe' });
test.eq(1, result.status);
test.eq('tunnel: inventory full after 1 of 5 blocks\n', result.stderr);

export {};
