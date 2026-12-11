// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/falling.ts — a falling-blocks puzzle: pieces drop into a well, complete rows disappear.
//
//   falling     left/right (a/d) move, up (w) turns, down (s) drops faster, space drops at once, p pauses, q quits

import { ColorIndex } from '/rom/lib/term';
import { defineCommand } from 'util';
import { takeScreen, isQuit, directionOf } from '/rom/lib/internal/games/app';
import { isSuspendKey, suspend } from '/rom/lib/internal/program';
import { Canvas } from '/rom/lib/internal/games/canvas';
import { FallingGame, type PieceKind } from '/rom/lib/internal/games/falling';
import { Key } from '/rom/lib/tty';
import { MS_PER_TICK } from '/rom/lib/internal/constants';

const WELL_WIDTH = 10;
const PANEL_WIDTH = 14;

export const command = defineCommand({
    name: 'falling',
    description: 'A falling-blocks puzzle. Arrows or WASD move and turn, space drops, p pauses, q quits.',
});

export function main(argv: string[]): void {
    command.parse(argv);

    let term = takeScreen();
    let canvas = new Canvas(term);
    // The well keeps its height for the game; a terminal too small for it pauses the game until it grows again.
    let wellHeight = Math.max(8, Math.min(20, canvas.height - 4));
    let game = new FallingGame(WELL_WIDTH, wellHeight);
    let paused = false;
    let best = 0;
    let ticks = 0;
    let timer: ReturnType<typeof setInterval> | undefined;

    const fits = (): boolean => canvas.height >= wellHeight + 4 && canvas.width >= 2 * WELL_WIDTH + 2;

    function cell(x: number, y: number, color: ColorIndex): void {
        canvas.put(x, y, '  ', ColorIndex.BLACK, color);
    }

    function preview(x: number, y: number, kind: PieceKind): void {
        for (let c of kind.cells) cell(x + 2 * c.x, y + c.y, kind.color);
    }

    /** The timer only runs while the game does. */
    function sync(): void {
        let running = !paused && !game.over && fits();
        if (running && timer === undefined) timer = setInterval(tick, MS_PER_TICK);
        else if (!running && timer !== undefined) { clearInterval(timer); timer = undefined; }
    }

    function draw(): void {
        sync();
        canvas.clear();
        if (!fits()) {
            canvas.put(0, 0, 'falling: too small', ColorIndex.RED);
            canvas.flush();
            return;
        }
        let wide = canvas.width >= 2 * WELL_WIDTH + 2 + 2 + PANEL_WIDTH;
        let total = 2 * WELL_WIDTH + 2 + (wide ? 2 + PANEL_WIDTH : 0);
        let ox = Math.floor((canvas.width - total) / 2);
        let oy = Math.floor((canvas.height - (wellHeight + 1)) / 2);
        canvas.fill(ox, oy, 2 * WELL_WIDTH + 2, wellHeight + 1, ColorIndex.GRAY);
        canvas.fill(ox + 1, oy, 2 * WELL_WIDTH, wellHeight, ColorIndex.BLACK);
        for (let y = 0; y < wellHeight; y++) {
            for (let x = 0; x < WELL_WIDTH; x++) {
                if (game.grid[y][x] >= 0) cell(ox + 1 + 2 * x, oy + y, game.grid[y][x] as ColorIndex);
            }
        }
        let piece = game.current;
        if (piece !== undefined) {
            let ghost = game.landingY();
            for (let c of piece.cells) {
                if (ghost + c.y >= 0) canvas.put(ox + 1 + 2 * (piece.x + c.x), oy + ghost + c.y, '::', ColorIndex.GRAY);
            }
            for (let c of piece.cells) {
                if (piece.y + c.y >= 0) cell(ox + 1 + 2 * (piece.x + c.x), oy + piece.y + c.y, piece.kind.color);
            }
        }
        let info = [
            `score ${game.score}`, `lines ${game.lines}`, `level ${game.level}`, `best  ${best}`,
        ];
        let px = ox + 2 * WELL_WIDTH + 4;
        if (wide) {
            info.forEach((line, i) => canvas.put(px, oy + i, line, ColorIndex.YELLOW));
            canvas.put(px, oy + 5, 'next', ColorIndex.WHITE);
            preview(px, oy + 6, game.next);
            canvas.put(px, oy + wellHeight - 1, 'p pause q quit', ColorIndex.GRAY);
        } else {
            canvas.put(0, 0, `score ${game.score}  lines ${game.lines}`, ColorIndex.YELLOW);
        }
        let message = game.over ? ['Game over', 'Enter: again', 'q: quit'] : paused ? ['Paused', 'p: continue'] : [];
        if (message.length > 0) canvas.banner(message, ColorIndex.WHITE, ColorIndex.BLUE);
        canvas.flush();
    }

    function afterChange(): void {
        if (game.over) best = Math.max(best, game.score);
        draw();
    }

    function tick(): void {
        if (paused || game.over || !fits()) return;
        if (++ticks < game.interval) return;
        ticks = 0;
        game.drop();
        afterChange();
    }

    process.stdin.on('keydown', (key) => {
        if (isQuit(key)) process.exit();
        if (isSuspendKey(key)) {
            if (!game.over) paused = true;
            draw();
            suspend();
            return;
        }
        if (game.over) {
            if (key.code === Key.ENTER) {
                game = new FallingGame(WELL_WIDTH, wellHeight);
                ticks = 0;
            }
            draw();
            return;
        }
        if (key.key === 'p' || key.key === 'P') paused = !paused;
        else if (!paused && fits()) {
            let direction = directionOf(key);
            if (direction === 'left') game.move(-1);
            else if (direction === 'right') game.move(1);
            else if (direction === 'up') game.rotate();
            else if (direction === 'down') { if (game.drop()) game.score++; ticks = 0; }
            else if (key.key === ' ') { game.hardDrop(); ticks = 0; }
        }
        afterChange();
    });
    process.on('SIGCONT', () => {
        canvas.invalidate();
        draw();
    });
    process.stdout.on('resize', () => {
        canvas.resize();
        draw();
    });
    draw();
}
