// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The init of ComputerBootstrap.runGraal: as the root process of the computer (booted by the firmware, after
// /rom/os/init) it imports /test.mjs (an ES module, with the ROM mounted at /rom) and reports whether that failed.
'use strict';
const assertion = require('assertion');
const system = require('internal/system');
import('/test.mjs').then(() => {
    assertion.assert(true);
    system.shutdown();
}, e => {
    try {
        assertion.assert(false, e != null && e.stack !== undefined ? String(e.stack) : String(e));
    } catch (ignored) {
        // The failure is recorded.
    }
    system.shutdown();
});
