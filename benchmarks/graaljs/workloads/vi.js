// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The vi editor core: edits with undo/redo, word motions across a 300-line buffer, and regex search.
const { TextBuffer } = require('/rom/lib/internal/vi/buffer');
const motions = require('/rom/lib/internal/vi/motions');
const search = require('/rom/lib/internal/vi/search');

const text = Array.from({ length: 300 }, (_, i) =>
    `    let value${i} = compute(${i}, "text ${i % 7}") + other[${i}]; // line ${i}`).join('\n');

exports.run = () => {
    const buffer = new TextBuffer(text);
    let cursor = { line: 0, col: 0 };
    let n = 0;
    for (let i = 0; i < 400; i++) {
        const target = motions.runMotion(i % 3 === 0 ? 'e' : 'w', {
            buffer, cursor, count: 1, counted: false, want: 0, top: 0, rows: 20,
        });
        if (target === undefined) break;
        cursor = target.pos;
        n++;
    }
    for (let i = 0; i < 40; i++) {
        buffer.begin({ line: i, col: 0 });
        buffer.insert({ line: i, col: 4 }, 'inserted ');
        buffer.delete({ line: i + 1, col: 0 }, { line: i + 1, col: 8 });
        buffer.end({ line: i, col: 0 });
    }
    for (let i = 0; i < 40; i++) buffer.undo();
    for (let i = 0; i < 40; i++) buffer.redo();
    const regex = search.compile('compute\\(\\d+', { ignorecase: false, smartcase: true });
    let pos = { line: 0, col: 0 };
    for (let i = 0; i < 100; i++) {
        const found = search.search(buffer, regex, pos, true, true);
        if (found === undefined) break;
        pos = found.pos;
        n++;
    }
    return n + buffer.text().length;
};
