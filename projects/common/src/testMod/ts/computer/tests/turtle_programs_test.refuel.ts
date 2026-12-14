// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel: one item, a count, --until, --no-wait, --status and the failures (empty slot, nothing to refuel from, a level
// beyond the capacity). Each coal burns in the turtle's burner; the burn rate is raised so that it takes a tick.
import turtle from 'turtle';
import { spawnSync } from 'child_process';

function run(...args: string[]) {
    let result = spawnSync('/rom/bin/turtle/refuel', args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

test.eq(0, turtle.getEnergy(), 'starts empty');

let one = run();
test.eq(0, one.status, one.err);
test.assert(/^Refuelled with 1 item; energy is \d+ \/ \d+\n$/.test(one.out), one.out);
test.eq(3, turtle.getItemCount(0), 'one coal burnt');
let afterOne = turtle.getEnergy();
test.assert(afterOne > 0, 'energy rose');

let two = run('2');
test.eq(0, two.status, two.err);
test.eq(1, turtle.getItemCount(0), 'two more coals burnt');
let afterTwo = turtle.getEnergy();
test.assert(afterTwo > afterOne, 'energy rose again');

// --until burns only what the level needs: the last coal.
let until = run('--until', String(afterTwo + 1));
test.eq(0, until.status, until.err);
test.eq(0, turtle.getItemCount(0), 'the last coal burnt');
test.assert(turtle.getEnergy() > afterTwo, 'level reached');

// --no-wait lights one coal and returns; --status shows the flame.
turtle.select(1);
let noWait = run('--no-wait');
test.eq(0, noWait.status, noWait.err);
test.assert(/^Lit minecraft:coal; energy is \d+ \/ \d+\n$/.test(noWait.out), noWait.out);
test.eq(0, turtle.getItemCount(1), 'the coal of slot 1 is lit');
let status = run('--status');
test.eq(0, status.status, status.err);
// The coal burns within a tick here: the flame may be out already.
test.assert(/^Energy: \d+ \/ \d+ FE\nBurner: empty, mode off\nFlame: (out|minecraft:coal, )/.test(status.out), status.out);
turtle.select(0);

let empty = run();
test.eq(1, empty.status);
test.eq('refuel: slot 0 is empty\n', empty.err);

let none = run('all');
test.eq(1, none.status);
test.eq('refuel: nothing to refuel from (no fuel, energy items, batteries or tanks)\n', none.err);

let beyond = run('--until', '999999999999');
test.eq(1, beyond.status);
test.assert(/^refuel: 999999999999: More than the capacity/.test(beyond.err), beyond.err);

export {};
