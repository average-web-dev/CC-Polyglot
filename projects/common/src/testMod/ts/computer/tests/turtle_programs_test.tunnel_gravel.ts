// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel under gravel: blocks that fall into the hole after the dig are dug too, the tunnel stays 2 high.
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/tunnel', ['5'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);

export {};
