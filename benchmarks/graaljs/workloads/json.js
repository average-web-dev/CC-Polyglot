// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// JSON round trips of turtle inspect / inventory-like data (config files, modem messages).
const slots = Array.from({ length: 16 }, (_, i) => ({
    slot: i + 1, name: `minecraft:item_${i}`, count: (i * 7) % 64, tags: { [`minecraft:tag_${i % 4}`]: true },
}));
const block = { name: 'minecraft:oak_log', state: { axis: 'y' }, tags: { 'minecraft:logs': true }, pos: [1, 2, 3] };

exports.run = () => {
    let n = 0;
    for (let i = 0; i < 120; i++) {
        const text = JSON.stringify({ id: i, slots, block, time: 1234.5 + i }, null, i % 2 ? 2 : undefined);
        const back = JSON.parse(text);
        n += text.length + back.slots.length;
    }
    return n;
};
