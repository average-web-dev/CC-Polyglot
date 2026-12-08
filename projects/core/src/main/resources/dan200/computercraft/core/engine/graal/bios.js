// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The bios of the GraalJS prototype (#83): no ROM, no event loop, no async. It prints some facts about the computer
// through the native modules and then runs /startup.js from the computer's drive, if there is one.
(function (natives, run, info) {
    'use strict';

    const system = natives['internal/system'];
    const fs = natives['internal/fs'];
    const screen = natives['internal/screen'];

    // Without host access these cannot reach Java, but scripts should not see them at all.
    for (const name of ['Java', 'Packages', 'java', 'javax', 'javafx', 'com', 'org', 'edu', 'net', 'Polyglot', 'Graal']) {
        delete globalThis[name];
    }

    screen.activate();
    const stdout = screen.getConsole(0).getStdout();
    const write = text => { stdout.write(String(text)); };
    const format = value => typeof value === 'string' ? value : JSON.stringify(value);
    const log = (...args) => write(args.map(format).join(' ') + '\r\n');

    Object.defineProperty(globalThis, 'console', {
        value: Object.freeze({ log, info: log, warn: log, error: log }), writable: true, configurable: true,
    });
    Object.defineProperty(globalThis, 'require', {
        value: name => {
            const module = natives[name];
            if (module === undefined) throw new Error(`Cannot find module '${name}' (the GraalJS prototype only has native modules)`);
            return module;
        },
        writable: true, configurable: true,
    });

    log(`CC: Rhino on ${info.engine}`);
    log(`Computer #${system.getComputerID()}, label ${format(system.getComputerLabel())}, host ${info.host}`);
    log(`clock ${system.clock()} s, epoch ${system.epoch('utc')} ms`);
    log(`Native modules: ${Object.keys(natives).filter(name => !name.includes('/promises')).join(' ')}`);
    log(`/: ${Array.from(fs.readdirSync("/")).join(" ")}`);

    if (fs.existsSync('/startup.js')) {
        log('Running /startup.js');
        run(fs.readFileSync('/startup.js', 'utf8'), '/startup.js');
        log('/startup.js finished');
    } else {
        log('No /startup.js on this computer.');
    }
})
