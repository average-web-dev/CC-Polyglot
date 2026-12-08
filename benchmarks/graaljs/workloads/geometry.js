// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// geometry (Vector/Point, validated, immutable) and color (Color parsing, blending) as a turtle navigator uses them.
const { Vector } = require('/rom/lib/geometry');
const { Color } = require('/rom/lib/color');

exports.run = () => {
    let acc = Vector.ZERO;
    for (let i = 0; i < 1500; i++) {
        const v = new Vector(i % 5 - 2, i % 3 - 1, i % 7 - 3);
        acc = acc.add(v.mul(0.5)).sub(Vector.UP).normalize().cross(Vector.EAST).add(v);
        acc = acc.round();
    }
    let c = Color.from('#3366cc');
    let n = 0;
    for (let i = 0; i < 1500; i++) {
        c = c.lighten(0.01).darken(0.005).withAlpha(0.9).add(Color.from(0x102030));
        n += c.toNumber() & 0xff;
        n += c.toString().length;
    }
    return n + acc.length();
};
