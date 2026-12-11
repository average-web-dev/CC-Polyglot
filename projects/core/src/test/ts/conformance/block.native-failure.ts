// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import { codeOf, fail, reply } from './lib';

try {
    conformance.delayFail();
    fail('the call did not fail');
} catch (e) {
    reply(codeOf(e));
}
