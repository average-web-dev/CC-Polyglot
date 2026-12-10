// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate empties a full inventory into the chest and carries on.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/excavate', ['2', '--depth', '1'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.assert(/Done: 1 layer\n$/.test(result.stdout), result.stdout);

export {};
