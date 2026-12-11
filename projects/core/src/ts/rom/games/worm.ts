// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/worm.ts — a snake-style game: steer the worm to the food, never into a wall or yourself.
//
//   worm        arrows / WASD / hjkl steer, p pauses, q quits; the field follows the terminal's size

import { ColorIndex } from '/rom/lib/term';
import { defineCommand } from 'util';
import { takeScreen, isQuit, directionOf } from '/rom/lib/internal/games/app';
import { isSuspendKey, suspend } from '/rom/lib/internal/program';
import { Canvas } from '/rom/lib/internal/games/canvas';
import { WormGame } from '/rom/lib/internal/games/worm';
import { Key } from '/rom/lib/tty';
import { MS_PER_TICK } from '/rom/lib/internal/constants';

type Phase = 'ready' | 'playing' | 'paused' | 'over';

const HINT = 'p pause q quit';

export const command = defineCommand({
    name: 'worm',
    description: 'A snake-style game. Arrows, WASD or hjkl steer, p pauses, q quits.',
});

export function main(argv: string[]): void {
    command.parse(argv);

    let term = takeScreen();
    let canvas = new Canvas(term);
    let phase: Phase = 'ready';
    let best = 0;
    let game = newGame();
    let ticks = 0;
    let timer: ReturnType<typeof setInterval> | undefined;

    function fieldSize(): { w: number; h: number } {
        return { w: Math.floor((canvas.width - 2) / 2), h: canvas.height - 3 };
    }

    /** Too small to play: the game stands still (and keeps its field) until the terminal grows again. */
    function tooSmall(): boolean {
        let { w, h } = fieldSize();
        return w < 8 || h < 5;
    }

    function newGame(): WormGame {
        let { w, h } = fieldSize();
        return new WormGame(Math.max(w, 1), Math.max(h, 1));
    }

    /** The timer only runs while the game does. */
    function sync(): void {
        let running = phase === 'playing' && !tooSmall();
        if (running && timer === undefined) timer = setInterval(tick, MS_PER_TICK);
        else if (!running && timer !== undefined) { clearInterval(timer); timer = undefined; }
    }

    function draw(): void {
        sync();
        canvas.clear();
        if (tooSmall()) {
            canvas.put(0, 0, 'worm: too small', ColorIndex.RED);
            canvas.flush();
            return;
        }
        let { w, h } = fieldSize();
        let ox = Math.floor((canvas.width - (2 * w + 2)) / 2);
        let status = ` worm  score ${game.score}  best ${best}`;
        canvas.put(0, 0, status, ColorIndex.YELLOW);
        if (status.length + HINT.length + 2 <= canvas.width) canvas.put(canvas.width - HINT.length - 1, 0, HINT, ColorIndex.GRAY);
        canvas.fill(ox, 1, 2 * w + 2, h + 2, ColorIndex.GRAY);
        canvas.fill(ox + 1, 2, 2 * w, h, ColorIndex.BLACK);
        if (game.food !== undefined) canvas.put(ox + 1 + 2 * game.food.x, 2 + game.food.y, '<>', ColorIndex.WHITE, ColorIndex.RED);
        game.body.forEach((c, i) => {
            canvas.put(ox + 1 + 2 * c.x, 2 + c.y, i === 0 ? ':]' : '  ', ColorIndex.BLACK, i === 0 ? ColorIndex.LIME : ColorIndex.GREEN);
        });
        let message = phase === 'ready' ? ['Press an arrow key', 'to start']
            : phase === 'paused' ? ['Paused', 'p: continue']
            : phase === 'over' ? ['Game over', 'Enter: again', 'q: quit'] : [];
        if (message.length > 0) canvas.banner(message, ColorIndex.WHITE, ColorIndex.BLUE);
        canvas.flush();
    }

    function tick(): void {
        if (phase !== 'playing' || tooSmall()) return;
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
        if (isSuspendKey(key)) {
            if (phase === 'playing') phase = 'paused';
            draw();
            suspend();
            return;
        }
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
    process.on('SIGCONT', () => {
        canvas.invalidate();
        draw();
    });
    process.stdout.on('resize', () => {
        canvas.resize();
        if (!tooSmall()) {
            let { w, h } = fieldSize();
            if (phase === 'ready') {
                game = newGame();
            } else {
                game.resize(w, h);
                if (game.over && phase !== 'over') { phase = 'over'; best = Math.max(best, game.score); }
            }
        }
        draw();
    });
    draw();
}
