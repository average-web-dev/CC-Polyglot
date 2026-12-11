// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The cost of a frame drawn through a TTY write stream (#57): native pipe writes and nanoseconds per frame for a vi
// redraw, image.drawImage and Term.tabulate on a 51×19 virtual TTY. The results go to /bench.txt (TtyDrawBenchmark).

import fs from 'fs';
import * as image from 'image';
import { ColorIndex, Term } from 'term';
import { TTY, WriteStream } from 'tty';

// Plain requires: an import would compile the ROM source into this program.
const Editor: new (io: unknown, path?: string) => any = (require('/rom/lib/internal/vi/editor') as any).Editor;
const View: new (term: Term, editor: unknown) => { draw(): void; invalidate(): void } =
    (require('/rom/lib/internal/vi/view') as any).View;

const WIDTH = 51, HEIGHT = 19;
const WARMUP = 20, FRAMES = 200;
/** Frames between yields, so the watchdog does not end the program. */
const BATCH = 20;

const tty = new TTY(WIDTH, HEIGHT);
const pipe = tty.handle.getStdout();
let writes = 0, bytes = 0;
const counting = {
    write(data: string): boolean {
        writes++;
        bytes += data.length;
        return pipe.write(data);
    },
} as unknown as PipeHandle;
const stream = new WriteStream(tty.handle, counting, 1);
const term = new Term({ stdin: tty.stdin, stdout: stream } as unknown as TTY);

function drain(): void {
    for (let data = pipe.tryRead(); data !== undefined && data !== null && data !== ''; data = pipe.tryRead()) { /* discard */ }
}

const results: string[] = [];

const yieldNow = (): Promise<void> => new Promise((resolve) => setTimeout(resolve, 0));

async function measure(name: string, frame: () => void): Promise<void> {
    fs.appendFileSync('/progress.txt', name + '\n');
    for (let i = 0; i < WARMUP; i++) { frame(); drain(); }
    await yieldNow();
    writes = 0;
    bytes = 0;
    let total = 0n;
    for (let i = 0; i < FRAMES; i++) {
        let start = process.hrtime.bigint();
        frame();
        total += process.hrtime.bigint() - start;
        drain();
        if (i % BATCH === BATCH - 1) await yieldNow();
    }
    let line = `${name.padEnd(26)} ${String(writes / FRAMES).padStart(6)} writes/frame ${String(Math.round(bytes / FRAMES)).padStart(6)} B/frame `
        + `${String(total / BigInt(FRAMES)).padStart(10)} ns/frame`;
    results.push(line);
}

// vi: a highlighted JavaScript file, redrawn completely, and redrawn after one typed character (one changed row).
const source = Array.from({ length: 40 }, (_, i) => `const value${i} = compute(${i}, 'text', [1, 2, 3]); // line ${i}`).join('\n');
const files: Record<string, string> = { '/f.js': source };
const io = { read: (path: string) => files[path], write: (path: string, text: string) => { files[path] = text; }, list: () => [] };
const editor = new Editor(io, '/f.js');
const view = new View(term, editor);
await measure('vi full redraw', () => { view.invalidate(); view.draw(); });
let toggle = false;
await measure('vi one changed row', () => {
    toggle = !toggle;
    editor.buffer.delete({ line: 0, col: 0 }, { line: 0, col: 1 });
    editor.buffer.insert({ line: 0, col: 0 }, toggle ? 'C' : 'c');
    view.draw();
});

// vi scrolling: the view moves one line down and back up (Ctrl+E / Ctrl+Y).
let down = false;
editor.cursor = { line: 10, col: 0 };
await measure('vi scroll one line', () => {
    down = !down;
    editor.top = down ? 1 : 0;
    view.draw();
});

// image: a full-screen picture.
const picture: (ColorIndex | null)[][] = Array.from({ length: HEIGHT },
    (_, y) => Array.from({ length: WIDTH }, (_, x) => ((x + y) % 16) as ColorIndex));
await measure('image.drawImage', () => image.drawImage(term, picture, { x: 0, y: 0 }));

// tabulate: 60 words in columns.
const words = Array.from({ length: 60 }, (_, i) => `word${i}`);
await measure('Term.tabulate', () => term.tabulate(words));

fs.writeFileSync('/bench.txt', results.join('\n') + '\n');

export {};
