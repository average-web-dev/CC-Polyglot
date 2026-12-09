// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A minimal bios of a GraalJS computer, without the ROM (Phase 18.2; GraalJSMachine.withOwnBios). It runs as the
// root process: it shows the first console, prints some facts, and runs /startup.js from the computer's drive as a
// process of its own, which Ctrl+C interrupts.
'use strict';
(function () {
    const kernel = require('internal/kernel');
    const kernelPromises = require('internal/kernel/promises');
    const system = require('internal/system');
    const fs = require('internal/fs');
    const screen = require('internal/screen');
    const events = require('internal/events');

    screen.activate();
    kernel.setOutput(screen.getConsole(0).getStdout());
    // The console is a terminal: a line ends with CR LF.
    const write = text => process.stdout.write(String(text).replace(/\n/g, '\r\n'));
    const format = value => typeof value === 'string' ? value : JSON.stringify(value);
    const log = (...args) => write(args.map(format).join(' ') + '\n');

    log('CC: Rhino on GraalJS');
    log(`Computer #${system.getComputerID()}, label ${format(system.getComputerLabel())}`);
    log(`/: ${Array.from(fs.readdirSync('/')).join(' ')}`);

    if (!fs.existsSync('/startup.js')) {
        log('No /startup.js on this computer.');
        return;
    }
    log('Running /startup.js');
    const pid = kernel.spawn({ program: '/startup.js', argv: ['/startup.js'], cwd: '/' });
    // Ctrl+C on the console and the terminate button: SIGINT for /startup.js (there is no shell or TTY session yet).
    const interrupt = () => kernel.kill(pid, 'SIGINT');
    events.on('terminate', interrupt);
    kernelPromises.waitpid(pid).then(status => {
        events.off('terminate', interrupt);
        log(`/startup.js finished (exit code ${status.code}${status.signal ? ', ' + status.signal : ''})`);
    });
})();
