// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/worm.ts — a snake-style game: steer the worm to the food, never into a wall or yourself.
//
//   worm        arrows / WASD / hjkl steer, p pauses, q quits; the field follows the terminal's size

import { ColorIndex } from '/rom/lib/term';
import { takeScreen, parseArgs, isQuit, directionOf } from '/rom/lib/internal/games/app';
import { Canvas } from '/rom/lib/internal/games/canvas';
import { WormGame } from '/rom/lib/internal/games/worm';
import { Key } from '/rom/lib/tty';

type Phase = 'ready' | 'playing' | 'paused' | 'over';

export function main(args: string[]): void {
    if (!parseArgs('worm', args, 'worm', 'A snake-style game. Arrows, WASD or hjkl steer, p pauses, q quits.')) return;

    let term = takeScreen();
    let canvas = new Canvas(term);
    let phase: Phase = 'ready';
    let best = 0;
    let game = newGame();
    let ticks = 0;

    function fieldSize(): { w: number; h: number } {
        return { w: Math.floor((canvas.width - 2) / 2), h: canvas.height - 3 };
    }

    function newGame(): WormGame {
        let { w, h } = fieldSize();
        return new WormGame(Math.max(w, 1), Math.max(h, 1));
    }

    function draw(): void {
        canvas.clear();
        let { w, h } = fieldSize();
        if (w < 8 || h < 5) {
            canvas.put(0, 0, 'worm: too small', ColorIndex.RED);
            canvas.flush();
            return;
        }
        let ox = Math.floor((canvas.width - (2 * w + 2)) / 2);
        canvas.put(0, 0, ` worm  score ${game.score}  best ${best}`, ColorIndex.YELLOW);
        canvas.put(canvas.width - 14, 0, 'p pause q quit', ColorIndex.GRAY);
        canvas.fill(ox, 1, 2 * w + 2, h + 2, ColorIndex.GRAY);
        canvas.fill(ox + 1, 2, 2 * w, h, ColorIndex.BLACK);
        if (game.food !== undefined) canvas.put(ox + 1 + 2 * game.food.x, 2 + game.food.y, '<>', ColorIndex.WHITE, ColorIndex.RED);
        game.body.forEach((c, i) => {
            canvas.put(ox + 1 + 2 * c.x, 2 + c.y, i === 0 ? ':]' : '  ', ColorIndex.BLACK, i === 0 ? ColorIndex.LIME : ColorIndex.GREEN);
        });
        let message = phase === 'ready' ? 'Press an arrow key to start'
            : phase === 'paused' ? 'Paused - p to continue'
            : phase === 'over' ? 'Game over - Enter: again, q: quit' : '';
        if (message !== '') {
            canvas.center(Math.floor(canvas.height / 2), ` ${message} `, ColorIndex.WHITE, ColorIndex.BLUE);
        }
        canvas.flush();
    }

    function tick(): void {
        if (phase !== 'playing') return;
        if (++ticks < game.interval) return;
        ticks = 0;
        if (!game.step()) {
            phase = 'over';
            best = Math.max(best, game.score);
        }
        draw();
    }

    process.stdin.on('keydown', (key) => {
        if (isQuit(key)) process.exit();
        let direction = directionOf(key);
        if (phase === 'over') {
            if (key.code === Key.ENTER) { game = newGame(); phase = 'ready'; }
        } else if (key.key === 'p' || key.key === 'P') {
            if (phase === 'playing') phase = 'paused'; else if (phase === 'paused') phase = 'playing';
        } else if (direction !== undefined) {
            if (phase === 'ready' || phase === 'paused') { phase = 'playing'; ticks = 0; }
            game.turn(direction);
        }
        draw();
    });
    process.stdout.on('resize', () => {
        canvas.resize();
        let { w, h } = fieldSize();
        if (w >= 1 && h >= 1) {
            game.resize(w, h);
            if (game.over && phase !== 'over') { phase = 'over'; best = Math.max(best, game.score); }
        }
        draw();
    });
    setInterval(tick, 50);
    draw();
}
