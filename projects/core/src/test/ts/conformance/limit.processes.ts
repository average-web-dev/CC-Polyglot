// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import kernel from 'internal/kernel';
import { args, codeOf, fail, receive, reply } from './lib';

const [first] = args();
if (first === 'child') {
    receive();
} else {
    const program = process.argv[1];
    const max = Number(first);
    let started = 0;
    try {
        for (let i = 0; i <= max; i++) {
            const info = kernel.spawn({ argv: ['conformance', program, 'child'], cwd: '/' });
            kernel.start(info.pid, { program, stdin: 'ignore', stdout: 'ignore', stderr: 'ignore' });
            started++;
        }
        fail('no limit after ' + started);
    } catch (e) {
        reply({ code: codeOf(e), started });
    }
}
