// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The rules of the games (worm, falling, paint) without a terminal. Run by StdioLibraryTest.

import * as prelude from './prelude';
import { parseNfp } from 'image';

// ROM internals are required, not imported: an import would pull the ROM source into the test program (so no types).
const { WormGame } = require('/rom/lang/js/lib/internal/games/worm') as any;
const { FallingGame, PIECES, rotate } = require('/rom/lang/js/lib/internal/games/falling') as any;
const { Picture, linePoints } = require('/rom/lang/js/lib/internal/games/paint') as any;

const eq = prelude.eq;

/** A random source returning `values` in turn. */
function sequence(...values: number[]): () => number {
    let i = 0;
    return () => values[i++ % values.length];
}

// ── worm ─────────────────────────────────────────────────────────────────────────

{
    let worm = new WormGame(10, 6, sequence(0));
    eq(worm.body.length, 3);
    eq(worm.direction, 'right');
    let head = worm.body[0];
    worm.step();
    eq(worm.body[0].x, head.x + 1, 'moves right');
    eq(worm.body.length, 3, 'same length');

    // A reversal is ignored; a turn takes effect on the next step.
    worm.turn('left');
    worm.step();
    eq(worm.direction, 'right', 'no reversal');
    worm.turn('down');
    worm.step();
    eq(worm.direction, 'down');

    // Eating grows the worm by two cells over the next steps and scores.
    let eater = new WormGame(10, 6, sequence(0));
    eater.food = { x: eater.body[0].x + 1, y: eater.body[0].y };
    eater.step();
    eq(eater.score, 10);
    eater.step();
    eater.step();
    eq(eater.body.length, 5, 'grown by two');
    eq(eater.food !== undefined && !eater.body.some((c: any) => c.x === eater.food!.x && c.y === eater.food!.y), true, 'food is on a free cell');

    // Walls end the game.
    let wall = new WormGame(6, 6, sequence(0));
    let steps = 0;
    while (wall.step()) steps++;
    eq(wall.over, true);
    eq(steps < 6, true);
    eq(wall.step(), false, 'a finished game does not move');

    // Running into itself ends the game; into the cell the tail leaves does not.
    let loop = new WormGame(10, 10, sequence(0));
    loop.body = [{ x: 3, y: 3 }, { x: 3, y: 4 }, { x: 4, y: 4 }, { x: 4, y: 3 }];
    loop.direction = 'up';
    loop.turn('right');
    eq(loop.step(), true, 'the tail cell is free in the same step');
    let knot = new WormGame(10, 10, sequence(0));
    knot.body = [{ x: 3, y: 3 }, { x: 3, y: 4 }, { x: 4, y: 4 }, { x: 5, y: 4 }, { x: 5, y: 3 }, { x: 4, y: 3 }, { x: 4, y: 2 }];
    knot.direction = 'up';
    knot.turn('right');
    eq(knot.step(), false, 'hits its own body');

    // Resizing: cells outside are cut off, food outside is moved.
    let shrink = new WormGame(20, 10, sequence(0.99));
    shrink.resize(8, 6);
    eq(shrink.food === undefined || (shrink.food.x < 8 && shrink.food.y < 6), true);
    eq(shrink.body.every((c: any) => c.x < 8 && c.y < 6), true);
}

// ── falling ──────────────────────────────────────────────────────────────────────

{
    eq(PIECES.length, 7);
    for (let kind of PIECES) {
        let cells = kind.cells;
        for (let i = 0; i < 4; i++) cells = rotate(cells, kind.size);
        eq(JSON.stringify(cells), JSON.stringify(kind.cells), kind.name + ' turns back after four rotations');
        eq(cells.every((c: any) => c.x >= 0 && c.y >= 0 && c.x < kind.size && c.y < kind.size), true, kind.name + ' stays in its box');
    }

    let game = new FallingGame(10, 12, sequence(0.5));
    eq(game.current !== undefined, true);
    let y = game.current!.y;
    game.drop();
    eq(game.current!.y, y + 1, 'falls');
    let x = game.current!.x;
    game.move(-1);
    eq(game.current!.x, x - 1, 'moves');
    for (let i = 0; i < 20; i++) game.move(-1);
    eq(game.current!.cells.every((c: any) => game.current!.x + c.x >= 0), true, 'stays in the well');

    // A hard drop settles the piece on the floor and the next one appears.
    let before = game.next;
    game.hardDrop();
    eq(game.current!.kind, before);
    eq(game.grid[11].some((c: any) => c >= 0), true, 'cells at the bottom');

    // Complete rows disappear and count.
    let rows = new FallingGame(4, 6, sequence(0.5));
    rows.grid[5] = [1, 1, 1, 1];
    rows.grid[4] = [1, -1, 1, 1];
    eq(rows.clearRows(), 1);
    eq(rows.grid[5].join(), '1,-1,1,1', 'rows above fall');
    eq(rows.lines, 1);

    // Blocked spawn ends the game.
    let full = new FallingGame(4, 3, sequence(0.3));
    for (let i = 0; i < 6 && !full.over; i++) full.hardDrop();
    eq(full.over, true, 'game over when the well is full');
}

// A piece lying on the floor turns by moving one row up.
{
    let game = new FallingGame(10, 8, sequence(0.1));
    let tee = PIECES.find((k: any) => k.name === 'tee');
    game.current = { kind: tee, cells: tee.cells.map((c: any) => ({ ...c })), x: 3, y: 6 };
    eq(game.rotate(), true, 'turns at the floor');
    eq(game.current!.y, 5, 'one row up');
    eq(game.current!.cells.every((c: any) => game.current!.y + c.y < 8), true);
}

// ── paint ────────────────────────────────────────────────────────────────────────

{
    let pic = new Picture();
    eq(pic.toNfp(), '');
    pic.checkpoint();
    pic.set(2, 1, 1);
    eq(pic.width, 3);
    eq(pic.height, 2);
    eq(pic.toNfp(), '\n  e\n', 'red is blit digit e');
    eq(pic.modified, true);

    // The format is image's: what is written is read back.
    let round = new Picture(parseNfp(pic.toNfp()));
    eq(round.get(2, 1), 1);
    eq(round.get(0, 0), null);

    pic.checkpoint();
    pic.line({ x: 0, y: 0 }, { x: 4, y: 0 }, 15);
    eq(pic.get(4, 0), 15);
    eq(pic.undo(), true);
    eq(pic.get(4, 0), null, 'undo takes the line away');
    eq(pic.get(2, 1), 1, 'but not the older pixel');
    eq(pic.redo(), true);
    eq(pic.get(4, 0), 15);

    let box = new Picture();
    box.box({ x: 3, y: 3 }, { x: 0, y: 0 }, 4, false);
    eq(box.get(1, 1), null, 'hollow');
    eq(box.get(0, 2), 4);
    eq(box.toNfp().split('\n').length, 5);
    box.fill({ x: 1, y: 1 }, 2, { x: 4, y: 4 });
    eq(box.get(1, 1), 2);
    eq(box.get(2, 2), 2);
    eq(box.get(0, 0), 4, 'the outline is the border of the fill');
    let filled = new Picture();
    filled.box({ x: 0, y: 0 }, { x: 1, y: 1 }, 15, true);
    eq(filled.toNfp(), '00\n00\n');

    eq(linePoints({ x: 0, y: 0 }, { x: 3, y: 0 }).length, 4);
    let diagonal = linePoints({ x: 0, y: 0 }, { x: 3, y: 3 });
    eq(diagonal.every((p: any) => p.x === p.y), true);
}
