// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// dance: the turtle ends where it started (and faces the same way).
import turtle from 'turtle';
import { spawnSync } from 'child_process';

let facing = JSON.stringify(turtle.getFacing());
let result = spawnSync('/rom/lang/js/bin/turtle/dance', [], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq(facing, JSON.stringify(turtle.getFacing()), 'same facing');

export {};
