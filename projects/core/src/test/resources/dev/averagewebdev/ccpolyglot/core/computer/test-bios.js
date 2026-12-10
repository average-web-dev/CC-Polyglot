// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The bios of ComputerBootstrap.runGraal: as the root process of a GraalJS computer it imports /test.mjs (an ES
// module, with GraalJS's build of the ROM mounted at /rom) and reports whether that failed.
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
