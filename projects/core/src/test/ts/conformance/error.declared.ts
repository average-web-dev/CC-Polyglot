// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import { codeOf, fail, reply } from './lib';

function failure(call: () => unknown, expected: ErrorConstructor, code: string): string {
    try {
        call();
    } catch (e) {
        if (!(e instanceof expected) || codeOf(e) !== code) fail(`expected ${expected.name} ${code}, got ${String(e)} ${String(codeOf(e))}`);
        return (e as Error).message;
    }
    fail('the call did not fail');
}

const result = conformance.twice(4);
const type = failure(() => conformance.twice('x' as unknown as number), TypeError, 'ERR_INVALID_ARG_TYPE');
const range = failure(() => conformance.twice(11), RangeError, 'ERR_OUT_OF_RANGE');
reply({ result, type, range });
