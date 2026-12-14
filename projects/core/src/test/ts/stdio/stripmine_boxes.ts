// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine with shulker boxes and other items that hold items (internal/turtle_stash) in a simulated world
// (stripmine-world.ts): a box module, several boxes, a carried box plugged in once needed, resuming after the computer
// stopped at any point, and no free module slot. Run by StdioLibraryTest.

import * as prelude from './prelude';
import {
    MODEM, COMPASS, isBox, makeWorld, runJob, snapshot, chestText,
    restartPoints, box, isEmptyBox, carriedBoxWorld, fullModulesWorld, BACKPACK,
    breathe,
} from './stripmine-world';

const eq = prelude.eq;

// What a job without boxes leaves in the chest.
let clean = makeWorld();
runJob(clean);


{
    // A box module: what is mined goes into it and from there into the chest; the box stays, empty.
    let w = makeWorld();
    w.modules[0] = box();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(chestText(w), chestText(clean), 'the chest holds what it holds without a box');
    assert(w.boxMoves > 0, 'the ores went through the box');
    assert(isEmptyBox(w.modules[0]), 'the box is a module and empty at the end');
    eq(w.equips, 0, 'nothing was swapped');
}

{
    // Another mod's backpack (an item that holds items) as a module works as a box, and a carried one too.
    let w = makeWorld();
    w.boxSize = 1;
    w.modules[0] = { ...box(), name: BACKPACK };
    w.slots[12] = { ...box(), name: BACKPACK };
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    eq(chestText(w), chestText(clean), 'the chest holds what it holds without a backpack');
    assert(w.boxMoves > 0, 'the ores went through the backpacks');
    assert(w.equips >= 1, `the full backpack was swapped (${w.equips} swaps)`);
    let packs = [...w.modules, ...w.slots].filter((s) => s?.name === BACKPACK);
    eq(packs.length, 2, 'both backpacks are still there');
    assert(packs.every(isEmptyBox), 'both of them empty');
}

{
    // Boxes of one slot: the module, a carried one with iron (filled first) and an empty one, one after another.
    let w = makeWorld();
    w.boxSize = 1;
    w.modules[0] = box();
    w.slots[11] = box();
    w.slots[12] = box([{ name: 'minecraft:raw_iron', count: 2 }]);
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:raw_iron'), 5 + 2, 'the iron, also the iron of the carried box');
    eq(chest.get('minecraft:coal'), 1, 'the coal');
    assert(w.equips >= 2, `the boxes were swapped (${w.equips} swaps)`);
    let boxes = [...w.modules, ...w.slots].filter((s) => s !== null && isBox(s.name));
    eq(boxes.length, 3, 'all three boxes are still there');
    assert(boxes.every(isEmptyBox), 'all of them empty');
}

{
    // A carried box is plugged into a free module slot once it is needed.
    let w = carriedBoxWorld();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(w.equips, 1, 'the box was plugged in once');
    assert(isEmptyBox(w.modules[0]), 'the box is a module, empty');
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds went through the box into the chest');
    eq(chest.get('minecraft:raw_iron'), 5);

    // Restarts at any point end the same way.
    let expected = snapshot(w);
    let points = 0;
    for (let at of restartPoints(w)) {
        for (let before of [false, true]) {
            await breathe();
            let r = carriedBoxWorld();
            r.crashAt = at;
            r.crashBefore = before;
            let result = runJob(r);
            let where = `carried box, restart at action ${at}${before ? ' (before it)' : ''}`;
            eq(result.outcome.kind, 'done', `${where}: ${result.outcome.message}`);
            eq(snapshot(r), expected, where);
            points++;
        }
    }
    assert(points >= 40, `restarted at ${points} points`);
}

{
    // No free module slot: the carried box stays in the inventory, and the turtle unloads at the chest instead.
    let w = fullModulesWorld();
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    eq(w.equips, 0, 'nothing was plugged in');
    eq(w.modules.map((s) => s?.name).join(), [MODEM, COMPASS].join(), 'the modules stayed');
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds went into the chest');
    eq(chest.get('minecraft:raw_iron'), 5);
    assert(w.slots.some(isEmptyBox), 'the box is still carried, empty');
}
