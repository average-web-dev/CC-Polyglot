// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The rules of the falling-blocks and worm games, played by a simple seeded bot.
const { FallingGame } = require('/rom/lib/internal/games/falling');
const { WormGame } = require('/rom/lib/internal/games/worm');

function seeded(seed) {
    return () => (seed = (seed * 1103515245 + 12345) % 2147483648) / 2147483648;
}

exports.run = () => {
    let n = 0;
    const falling = new FallingGame(10, 18, seeded(7));
    for (let i = 0; i < 400 && !falling.over; i++) {
        if (i % 4 === 0) falling.rotate();
        falling.move(i % 3 - 1);
        if (!falling.drop()) n++;
    }
    const worm = new WormGame(40, 20, seeded(3));
    const dirs = ['right', 'down', 'left', 'up'];
    for (let i = 0; i < 600 && worm.step(); i++) {
        if (i % 9 === 0) worm.turn(dirs[(i / 9) % 4]);
        n++;
    }
    return n;
};
