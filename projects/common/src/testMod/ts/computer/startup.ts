// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Run by the gametest bios (see ManagedComputers.TEST_BIOS) on every JS computer in the test world. Runs the test
// program for this computer's label, and reports the result through the global `test` API. The program is imported
// as an ES module, so it may await at its top level (Phase 18.7a).
(function () {
    let system = require('system');
    let fs = require('fs');

    let label = system.getComputerLabel();
    if (label == null) return test.fail('Label a computer to use it.');

    // Booted again after its test passed or failed (its chunk was loaded again): the test is not run twice.
    if (test.isFinished()) return;

    let path = '/tests/' + label + '.js';
    // Not every computer in a test structure runs a test program: those without one just stay idle.
    if (!fs.existsSync(path)) return;

    const failed = (e: unknown) => test.fail(e != null && (e as Error).message !== undefined ? (e as Error).message : String(e));
    const passed = () => {
        console.log('Run ' + label);
        test.ok();
    };

    import(path).then(passed, failed);
})();

export {};
