// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The ROM's EventEmitter (class with #private state): on / once / emit / off, as streams and programs use it.
const { EventEmitter } = require('/rom/lib/internal/emitter');

exports.run = () => {
    const e = new EventEmitter();
    let n = 0;
    const listeners = [];
    for (let i = 0; i < 20; i++) {
        const l = (a, b) => { n += a + b; };
        listeners.push(l);
        e.on('data', l);
    }
    for (let i = 0; i < 1500; i++) {
        e.emit('data', i, 1);
        e.once('end', () => { n++; });
        e.emit('end');
    }
    for (const l of listeners) e.off('data', l);
    return n;
};
