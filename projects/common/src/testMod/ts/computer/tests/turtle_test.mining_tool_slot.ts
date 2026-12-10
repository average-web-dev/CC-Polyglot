// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// turtle.isMiningTool with a slot (#81): slot 1 holds an iron pickaxe, slot 2 an iron axe, nothing is equipped.
import turtle from 'turtle';

test.eq(true, turtle.isMiningTool(1), 'a pickaxe in slot 1');
test.eq(false, turtle.isMiningTool(2), 'an axe in slot 2');
test.eq(false, turtle.isMiningTool(3), 'slot 3 is empty');
test.eq(false, turtle.isMiningTool('left'), 'nothing equipped');

function codeOf(fn: () => unknown): unknown {
    try {
        fn();
    } catch (e) {
        return (e as { code?: unknown }).code;
    }
    return 'no error';
}

test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(0)), 'slot 0');
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(17)), 'slot 17');
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(1.5)), 'slot 1.5');
test.eq('ERR_INVALID_ARG_TYPE', codeOf(() => turtle.isMiningTool(true as unknown as number)), 'a boolean');

export {};
