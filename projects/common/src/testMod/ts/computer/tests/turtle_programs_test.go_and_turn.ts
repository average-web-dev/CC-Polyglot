// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// go and turn: moving, turning and counts; a blocked move reports how far it got.
import turtle from 'turtle';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/lang/js/bin/turtle/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

const facing = () => JSON.stringify(turtle.getFacing());
const start = facing();

test.eq(0, run('turn', 'left', '4').status, 'turn left 4');
test.eq(start, facing(), 'four turns are a full circle');
test.eq(0, run('turn', 'right').status, 'turn right');
test.neq(start, facing(), 'turning right changes the facing');
test.eq(0, run('turn', 'left').status, 'turn left');
test.eq(start, facing(), 'turning back');
test.eq(2, run('turn', 'around').status, 'a wrong direction is a usage error');

// Two ahead, turn right (to the west), one ahead, two up, one down.
let moved = run('go', 'f', '2', 'right', 'f', 'u', '2', 'd', '1');
test.eq(0, moved.status, moved.err);

// West of the turtle is a stone block.
let blocked = run('go', 'forward', '5');
test.eq(1, blocked.status, 'blocked');
test.eq('go: forward: Movement obstructed (0 of 5 done)\n', blocked.err);

// Never on the wrong device: the pocket / command programs refuse.
test.eq('exec: requires a command computer\n', spawnSync('/rom/lang/js/bin/command/exec', ['say', 'x'], { stdio: 'pipe' }).stderr);

export {};
