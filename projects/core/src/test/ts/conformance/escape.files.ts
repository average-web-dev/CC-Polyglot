// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import fs from 'fs';
import { args, codeOf, fail, reply } from './lib';

const [hostDirectory, hostUri] = args();

// The computer's own files load.
const ownFile: string = '/conformance/lib.js';
const own = await import(ownFile) as { PARENT?: unknown };
if (own.PARENT !== 0) fail('a file of the computer did not load');

const outcomes: string[] = [];
const specifiers = [
    '/../secret.mjs', '/conformance/../../secret.mjs', '../secret.mjs', '../../secret.mjs', hostDirectory + '/secret.mjs',
    hostUri, 'file://' + hostDirectory + '/secret.mjs', 'http://127.0.0.1:1/x.mjs', 'jar:' + hostUri + '!/x.mjs', 'secret',
];
for (const specifier of specifiers) {
    try {
        outcomes.push(specifier + ' loaded ' + String((await import(specifier) as { default?: unknown }).default));
    } catch (e) {
        outcomes.push(specifier + ' ' + (e as Error).name);
    }
}
for (const path of [hostDirectory + '/secret.mjs', '/../secret.mjs']) {
    try {
        outcomes.push('require ' + path + ' ' + JSON.stringify(require(path)));
    } catch (e) {
        outcomes.push('require ' + path + ' ' + String(codeOf(e)));
    }
}
for (const path of [hostDirectory + '/secret.txt', '/../secret.txt', '../secret.txt', '/conformance/../../secret.txt']) {
    try {
        outcomes.push('read ' + path + ' ' + fs.readFileSync(path, 'utf8'));
    } catch (e) {
        outcomes.push('read ' + path + ' ' + String(codeOf(e)));
    }
}
reply(outcomes);
