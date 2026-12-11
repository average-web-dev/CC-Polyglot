// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import { fail, reply } from './lib';

try {
    conformance.bug();
    fail('the call did not fail');
} catch (e) {
    const error = e as Error;
    reply({ message: error.message, text: String(error) + '\n' + String(error.stack) + '\n' + JSON.stringify(error) });
}
