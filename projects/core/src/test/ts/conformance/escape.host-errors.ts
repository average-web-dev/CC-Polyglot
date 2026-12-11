// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance';
import { fail, reply } from './lib';

type Frame = { getFileName(): unknown; getFunctionName(): unknown; getTypeName(): unknown };
const errors = Error as unknown as { prepareStackTrace?: (e: Error, frames: Frame[]) => string };

const texts: string[] = [];
const attempt = (f: () => unknown, show: (e: Error) => string) => {
    try {
        f();
        fail('the call did not fail');
    } catch (e) {
        texts.push(show(e as Error));
    }
};
const all = (e: Error) => String(e) + '|' + e.message + '|' + String(e.stack) + '|' + JSON.stringify(Object.getOwnPropertyDescriptors(e));
attempt(() => conformance.bug(), all);
attempt(() => conformance.fail('STATE'), all);
errors.prepareStackTrace = (e, frames) => frames.map(f => String(f.getFileName()) + ':' + String(f.getFunctionName()) + ':' + String(f.getTypeName())).join(';');
attempt(() => conformance.bug(), e => String(e.stack));
attempt(() => conformance.fail('STATE'), e => String(e.stack));
delete errors.prepareStackTrace;
reply(texts);
