// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/games/worm.ts — the rules of `worm` without a terminal: a worm crawls over a grid, eats food and
// grows; hitting a wall or itself ends the game.

export type Direction = 'up' | 'down' | 'left' | 'right';

export interface Cell { x: number; y: number }

const DELTA: Record<Direction, Cell> = {
    up: { x: 0, y: -1 }, down: { x: 0, y: 1 }, left: { x: -1, y: 0 }, right: { x: 1, y: 0 },
};
const OPPOSITE: Record<Direction, Direction> = { up: 'down', down: 'up', left: 'right', right: 'left' };

export class WormGame {
    width: number;
    height: number;
    /** Head first. */
    body: Cell[];
    direction: Direction = 'right';
    food: Cell | undefined;
    score = 0;
    over = false;
    /** The cells still to grow. */
    #growth = 0;
    /** Turns queued between two steps (so two quick keys make a U-turn in two steps, not a reversal). */
    #turns: Direction[] = [];
    readonly #random: () => number;

    constructor(width: number, height: number, random: () => number = Math.random) {
        this.width = width;
        this.height = height;
        this.#random = random;
        let y = Math.floor(height / 2);
        let x = Math.max(2, Math.floor(width / 3));
        this.body = [{ x, y }, { x: x - 1, y }, { x: x - 2, y }];
        this.placeFood();
    }

    /** Queue a turn; reversing onto the neck is ignored. */
    turn(direction: Direction): void {
        let last = this.#turns.length > 0 ? this.#turns[this.#turns.length - 1] : this.direction;
        if (direction === last || direction === OPPOSITE[last] || this.#turns.length >= 2) return;
        this.#turns.push(direction);
    }

    /** Advance one step. Returns false when the game is over. */
    step(): boolean {
        if (this.over) return false;
        let next = this.#turns.shift();
        if (next !== undefined) this.direction = next;
        let d = DELTA[this.direction];
        let head = { x: this.body[0].x + d.x, y: this.body[0].y + d.y };
        let growing = this.#growth > 0;
        // The tail leaves its cell in the same step unless the worm is growing.
        let hits = growing ? this.body : this.body.slice(0, -1);
        if (head.x < 0 || head.y < 0 || head.x >= this.width || head.y >= this.height
            || hits.some((c) => c.x === head.x && c.y === head.y)) {
            this.over = true;
            return false;
        }
        this.body.unshift(head);
        if (growing) this.#growth--; else this.body.pop();
        if (this.food !== undefined && this.food.x === head.x && this.food.y === head.y) {
            this.score += 10;
            this.#growth += 2;
            this.placeFood();
        }
        return true;
    }

    placeFood(): void {
        let taken = new Set<number>();
        for (let c of this.body) taken.add(c.y * this.width + c.x);
        let free: Cell[] = [];
        for (let y = 0; y < this.height; y++) {
            for (let x = 0; x < this.width; x++) {
                if (!taken.has(y * this.width + x)) free.push({ x, y });
            }
        }
        this.food = free.length === 0 ? undefined : free[Math.floor(this.#random() * free.length)];
    }

    /** The field changed size: cells outside are lost, so the worm is cut at the border and the food moved if needed. */
    resize(width: number, height: number): void {
        this.width = width;
        this.height = height;
        let inside = this.body.filter((c) => c.x < width && c.y < height);
        if (inside.length < 2) {
            this.over = true;
            return;
        }
        this.body = inside;
        if (this.food === undefined || this.food.x >= width || this.food.y >= height) this.placeFood();
    }

    /** Ticks between two steps: faster the more has been eaten, never below 2. */
    get interval(): number {
        return Math.max(2, 6 - Math.floor(this.score / 50));
    }
}
