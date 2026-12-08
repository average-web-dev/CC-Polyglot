// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// console.log's formatting path: util.format with %o and util.inspect of an item-detail-like object.
const util = require('/rom/lib/util');

const item = {
    name: 'minecraft:diamond_pickaxe', count: 1, displayName: 'Diamond Pickaxe', maxCount: 1, damage: 12, maxDamage: 1561,
    tags: { 'minecraft:pickaxes': true, 'minecraft:enchantable/mining': true },
    enchantments: [{ name: 'minecraft:efficiency', level: 5 }, { name: 'minecraft:unbreaking', level: 3 }],
    pos: [10, 64, -20], nested: { a: { b: { c: [1, 2, 3, new Map([['k', 'v']])] } } },
};

exports.run = () => {
    let n = 0;
    for (let i = 0; i < 40; i++) {
        n += util.format('%s at %d: %o', 'turtle', i, item).length;
        n += util.inspect(item, { depth: 5, colors: i % 2 === 0 }).length;
    }
    return n;
};
