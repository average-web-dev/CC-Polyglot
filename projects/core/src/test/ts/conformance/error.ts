// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// error.<kind>: the error class follows the kind, the code and the fields become properties.
import conformance from 'conformance';
import { args, fail, reply } from './lib';

const classes: Record<string, ErrorConstructor> = {
    ARGUMENT_TYPE: TypeError, ARGUMENT_VALUE: TypeError, ARGUMENT_RANGE: RangeError, LIMIT: RangeError,
};

const kind = args()[0];
try {
    conformance.fail(kind);
    fail('the call did not fail');
} catch (e) {
    const expected = classes[kind] ?? Error;
    if (!(e instanceof expected) || (e as Error).name !== expected.name) fail(`${kind} became ${String(e)}`);
    const error = e as Error & { code?: unknown; detail?: unknown };
    reply({ code: error.code, message: error.message, detail: error.detail });
}
