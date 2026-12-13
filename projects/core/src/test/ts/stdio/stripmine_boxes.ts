// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine with shulker boxes and other items that hold items (internal/turtle_stash) in a simulated world (stripmine-world.ts): a box on a free
// side, several of them, and swapped with the pickaxe when no side is free, resuming after the computer stopped at any
// point of a swap. Run by StdioLibraryTest.

import * as prelude from './prelude';
import {
    PICKAXE, MODEM, isBox, makeWorld, OPTIONS, runJob, snapshot, chestText,
    restartPoints, box, isEmptyBox, swapWorld, BACKPACK,
    breathe,
} from './stripmine-world';

const eq = prelude.eq;

// What a job without boxes leaves in the chest.
let clean = makeWorld();
runJob(clean);


{
    // A box beside the pickaxe: what is mined goes into it and from there into the chest; the box stays, empty.
    let w = makeWorld();
    w.left = { name: PICKAXE, count: 1 };
    w.right = box();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(chestText(w), chestText(clean), 'the chest holds what it holds without a box');
    assert(w.boxMoves > 0, 'the ores went through the box');
    assert(isEmptyBox(w.right), 'the box is equipped and empty at the end');
    eq(w.left?.name, PICKAXE);
    eq(w.equips, 0, 'nothing was swapped');
}

{
    // Another mod's backpack (an item that holds items) beside the pickaxe works as a box, and a carried one too.
    let w = makeWorld();
    w.boxSize = 1;
    w.left = { name: PICKAXE, count: 1 };
    w.right = { ...box(), name: BACKPACK };
    w.slots[12] = { ...box(), name: BACKPACK };
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    eq(chestText(w), chestText(clean), 'the chest holds what it holds without a backpack');
    assert(w.boxMoves > 0, 'the ores went through the backpacks');
    assert(w.equips >= 1, `the full backpack was swapped (${w.equips} equips)`);
    let packs = [w.right, ...w.slots].filter((s) => s?.name === BACKPACK);
    eq(packs.length, 2, 'both backpacks are still there');
    assert(packs.every(isEmptyBox), 'both of them empty');
}

{
    // Boxes of one slot: the equipped one, a carried one with iron (filled first) and an empty one, one after another.
    let w = makeWorld();
    w.boxSize = 1;
    w.left = { name: PICKAXE, count: 1 };
    w.right = box();
    w.slots[11] = box();
    w.slots[12] = box([{ name: 'minecraft:raw_iron', count: 2 }]);
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:raw_iron'), 5 + 2, 'the iron, also the iron of the carried box');
    eq(chest.get('minecraft:coal'), 1, 'the coal');
    assert(w.equips >= 2, `the boxes were swapped (${w.equips} equips)`);
    let boxes = [w.right, ...w.slots].filter((s) => s !== null && isBox(s.name));
    eq(boxes.length, 3, 'all three boxes are still there');
    assert(boxes.every(isEmptyBox), 'all of them empty');
}


{
    // The pickaxe comes off for a moment once the inventory is full, a box takes its place, and it goes back on.
    let w = swapWorld();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(w.left?.name, PICKAXE, 'the pickaxe is back');
    eq(w.right?.name, MODEM, 'the modem stayed');
    assert(w.equips >= 2, `the pickaxe was swapped (${w.equips} equips)`);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds went through the box into the chest');
    eq(chest.get('minecraft:raw_iron'), 5);
    assert(w.slots.some(isEmptyBox), 'the box is carried again, empty');

    // Restarts at any point (in the middle of a swap too) end the same way.
    let expected = snapshot(w);
    let points = 0;
    for (let at of restartPoints(w)) {
        for (let before of [false, true]) {
            await breathe();
            let r = swapWorld();
            r.crashAt = at;
            r.crashBefore = before;
            let result = runJob(r);
            let where = `swap world, restart at action ${at}${before ? ' (before it)' : ''}`;
            eq(result.outcome.kind, 'done', `${where}: ${result.outcome.message}`);
            eq(r.left?.name, PICKAXE, `${where}: the pickaxe`);
            eq(snapshot(r), expected, where);
            points++;
        }
    }
    assert(points >= 40, `restarted at ${points} points`);
}

{
    // Swapping with boxes of one slot: the diamonds fill the first box, the next takes the rest; at the chest the full
    // box is emptied too.
    let w = swapWorld();
    w.boxSize = 1;
    w.slots[12] = box();
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds of the full box');
    eq(chest.get('minecraft:raw_iron'), 5);
    eq(w.left?.name, PICKAXE, 'the pickaxe is back');
    eq(w.slots.filter(isEmptyBox).length, 2, 'both boxes are carried again, empty');
}

{
    // The computer stopped in the middle of a swap: the box on the pickaxe's side, the pickaxe in the inventory.
    let w = swapWorld();
    w.left = box();
    w.slots[13] = { name: PICKAXE, count: 1 };
    let { outcome } = runJob(w, { ...OPTIONS, tunnels: 1 });
    eq(outcome.kind, 'done', outcome.message);
    eq(w.left?.name, PICKAXE, 'the pickaxe is back on');
}
