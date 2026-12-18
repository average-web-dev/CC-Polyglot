// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 25, the JS client beside CraftOS (20.7): `gps locate` with two CraftOS hosts and two JS ones finds its modem
// (2, 2, 4), and so does Lua's `gps/async`; rednet finds the CraftOS host "alpha" (computer 20), which echoes a Map
// (number keys stay numbers), a list and a broadcast.
import fs from 'fs';
import { spawnSync } from 'child_process';
import rednet from 'rednet/promises';

// The CraftOS hosts start cold: wait for them.
let output = '';
for (let attempt = 0; attempt < 60; attempt++) {
    let result = spawnSync('/rom/os/bin/gps', ['locate', '-t', '1'], { stdio: 'pipe' });
    if (result.status === 0) {
        output = result.stdout;
        break;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
}
test.eq('2 2 4\n', output, 'the position');

fs.writeFileSync('/locate.lua', 'local p = assert(require("gps/async").locate({ timeout = 2 }), "no position")\n'
    + 'print(p.x .. " " .. p.y .. " " .. p.z)\n');
let lua = spawnSync('/locate.lua', [], { stdio: 'pipe' });
test.eq('2 2 4\n', lua.stdout, 'the position in Lua: ' + lua.stderr);

let alpha: number | undefined;
for (let attempt = 0; attempt < 60 && alpha === undefined; attempt++) alpha = await rednet.lookup('echo', 'alpha', { timeout: 1 });
test.eq(20, alpha, 'the CraftOS host');
test.eq('[20,23]', JSON.stringify(await rednet.lookup('echo', undefined, { timeout: 1 })), 'both hosts of echo');

async function echo(message: unknown): Promise<unknown> {
    await rednet.send(20, message, 'echo');
    let reply = await rednet.receive({ protocol: 'echo-reply', from: 20, timeout: 10 });
    test.assert(reply !== null, 'no reply');
    return reply!.message;
}
let keyed = await echo(new Map<unknown, unknown>([[1, 'one'], [2, 'two'], ['n', 2]])) as Map<unknown, unknown>;
test.assert(keyed instanceof Map, 'a keyed table comes back as a Map');
test.eq('one', keyed.get(1));
test.eq(2, keyed.get('n'));
test.eq('[1,2,3]', JSON.stringify(await echo([1, 2, 3])), 'a list');

await rednet.broadcast('to all', 'echo');
let broadcast = await rednet.receive({ protocol: 'echo-reply', from: 20, timeout: 10 });
test.eq('to all', broadcast?.message, "the broadcast's reply");

export {};
