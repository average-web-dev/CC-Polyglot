// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// CommonJS style: require() of native and ROM modules is typed as well.
const fs = require('fs');
const turtle = require('turtle/promises');
const system = require('system');

async function run(): Promise<void> {
    let names: string[] = fs.readdirSync('/');
    let moved: boolean = await turtle.forward();
    system.sleep(1);
    console.log(names.length, moved);
}

module.exports = { run };
