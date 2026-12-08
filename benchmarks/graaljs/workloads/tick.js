// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// One event handled by a modest program: advance a game, parse a command, format a status line.
const util = require('/rom/lib/util');
const syntax = require('/rom/lib/internal/shell/syntax');
const { WormGame } = require('/rom/lib/internal/games/worm');

let seed = 1;
const random = () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
let worm = new WormGame(20, 10, random);
let tick = 0;

exports.run = () => {
    tick++;
    if (!worm.step()) worm = new WormGame(20, 10, random);
    const parsed = syntax.parse(`turtle go forward ${tick % 5} && echo moved`);
    const line = util.format('tick %d: %o', tick, { commands: parsed.length, over: worm.over });
    return line.length;
};
