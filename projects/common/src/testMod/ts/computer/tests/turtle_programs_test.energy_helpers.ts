// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The energy helpers never hang: with no energy storage next to the turtle nothing moves and they return 0.
import turtle from 'turtle';

test.eq(0, turtle.absorbUntil('left', 1000), 'absorbUntil without a source');
test.eq(0, turtle.transferUntil('left', 1000), 'transferUntil without a sink');
test.eq(0, turtle.chargeToFull('front'), 'chargeToFull');
test.eq(0, turtle.drainEmpty('front'), 'drainEmpty');
test.eq(0, turtle.absorbUntil('left', 0), 'nothing wanted');

let threw = false;
try {
    turtle.absorbUntil('left', Infinity);
} catch {
    threw = true;
}
test.assert(threw, 'a non-integer amount is an error');

export {};
