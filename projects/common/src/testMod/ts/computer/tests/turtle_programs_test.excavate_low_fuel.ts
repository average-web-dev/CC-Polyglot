// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// excavate with too little fuel: the turtle turns back in time for the way home.
import turtle from 'turtle';
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/excavate', ['3'], { stdio: 'pipe' });
test.eq(1, result.status);
test.assert(/^excavate: low fuel after 0 layers; back at the start\n$/.test(result.stderr), result.stderr);
test.assert(turtle.getEnergy() >= 0, 'energy is never negative');

export {};
