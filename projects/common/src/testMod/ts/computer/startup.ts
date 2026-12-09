// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Run by the gametest bios (see ManagedComputers.TEST_BIOS) on every JS computer in the test world. Runs the test
// program for this computer's label, and reports the result through the global `test` API. On GraalJS the program is
// imported, so it may await at its top level (Phase 18.7a); Rhino's build of it blocks there instead (async.unwrap).
(function () {
    let system = require('system');
    let fs = require('fs');

    let label = system.getComputerLabel();
    if (label == null) return test.fail('Label a computer to use it.');

    let path = '/tests/' + label + '.js';
    // Not every computer in a test structure runs a test program: those without one just stay idle.
    if (!fs.existsSync(path)) return;

    const failed = (e: unknown) => test.fail(e != null && (e as Error).message !== undefined ? (e as Error).message : String(e));
    const passed = () => {
        console.log('Run ' + label);
        test.ok();
    };

    // GraalJS imports the program as an ES module (top-level await); the Rhino build is CommonJS.
    if ((require('internal/kernel') as { engine(): string }).engine() === 'graaljs') {
        (require('internal/process') as { importModule(path: string): Promise<unknown> }).importModule(path).then(passed, failed);
        return;
    }
    try {
        require(path);
    } catch (e) {
        return failed(e);
    }
    passed();
})();

export {};
