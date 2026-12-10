// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel stops at bedrock and says how far it got.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/tunnel', ['6'], { stdio: 'pipe' });
test.eq(1, result.status);
test.eq('tunnel: reached bedrock after 3 of 6 blocks\n', result.stderr);

export {};
