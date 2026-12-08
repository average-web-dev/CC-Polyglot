// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Node's POSIX path module as programs use it (resolve, join, relative, parse).
const path = require('/rom/lib/path');

exports.run = () => {
    let n = 0;
    for (let i = 0; i < 800; i++) {
        const p = path.resolve('/home/user', '../rom/./lib', `dir${i % 9}`, '..', `file${i}.ts`);
        n += path.join('/rom', 'bin', '..', 'lib', p).length;
        n += path.relative('/home/user/projects', p).length;
        n += path.parse(p).name.length + path.extname(p).length + path.basename(p, '.ts').length;
        n += path.normalize('/a//b/../c/./d/' + i).length;
    }
    return n;
};
