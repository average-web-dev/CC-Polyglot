// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// turtle.isMiningTool with a slot (#81): slot 0 holds an iron pickaxe, slot 1 an iron axe, nothing is equipped.
import turtle from 'turtle';

test.eq(true, turtle.isMiningTool(0), 'a pickaxe in slot 0');
test.eq(false, turtle.isMiningTool(1), 'an axe in slot 1');
test.eq(false, turtle.isMiningTool(2), 'slot 2 is empty');
test.eq(false, turtle.isMiningTool('left'), 'nothing equipped');

function codeOf(fn: () => unknown): unknown {
    try {
        fn();
    } catch (e) {
        return (e as { code?: unknown }).code;
    }
    return 'no error';
}

test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(-1)), 'slot -1');
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(16)), 'slot 16');
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.isMiningTool(1.5)), 'slot 1.5');
test.eq('ERR_INVALID_ARG_TYPE', codeOf(() => turtle.isMiningTool(true as unknown as number)), 'a boolean');

export {};

// A normal turtle's slots count from 0 to 8 in JS: the first slot is 0, 9 is out of range (an index: the error says
// so, with the turtle's real range rather than the largest tier's).
test.eq(9, turtle.getInventorySize(), 'a normal turtle has 9 slots');
turtle.select(0);
test.eq(0, turtle.getSelectedSlot(), 'the first slot is 0');
test.eq('minecraft:iron_pickaxe', turtle.getItemDetail(0)?.name, 'slot 0 holds the pickaxe');
turtle.select(8);
test.eq(8, turtle.getSelectedSlot(), 'the last slot is 8');
let selectError: unknown = null;
try {
    turtle.select(9);
} catch (e) {
    selectError = e;
}
test.eq('ERR_OUT_OF_RANGE', (selectError as { code?: unknown } | null)?.code, 'slot 9 is out of range');
test.assert(String((selectError as Error).message).includes('<= 8'), String((selectError as Error).message));
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.getItemCount(9)), 'getItemCount(9)');
test.eq('ERR_OUT_OF_RANGE', codeOf(() => turtle.transferTo(9)), 'transferTo(9)');
turtle.select(0);
