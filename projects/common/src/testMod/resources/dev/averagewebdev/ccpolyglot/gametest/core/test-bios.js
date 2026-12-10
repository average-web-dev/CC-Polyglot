// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The bios of every JS computer in the test world (ManagedComputers), in place of the real ROM boot sequence. It
// installs the `process` and `console` globals (from the ROM), exposes the `test` API as a global with assertion
// helpers (declared in src/testMod/ts/types/test.d.ts) and runs /startup.js, which runs /tests/<label>.js.

// Like the real bios: install the `process` and `console` globals (and the terminal driver) first.
require('/rom/lib/internal/globals');

(function () {
    var fs = require('fs');
    var native = require('test');

    function describe(value) {
        return typeof value === 'string' ? JSON.stringify(value) : String(value);
    }

    var test = {
        ok: function (marker) { native.ok(marker); },
        fail: function (message) { native.fail(String(message)); },
        isFinished: function () { return native.isFinished(); },
        log: function (message) { native.log(String(message)); },
        queueEvent: function (event) { native.queueEvent(String(event)); },
        runFaultyTurtleCommand: function (message) { return native.runFaultyTurtleCommand(String(message)); },
        assert: function (value, message) {
            if (value) return value;
            test.fail(message !== undefined ? message : 'Assertion failed');
        },
        eq: function (expected, actual, message) {
            if (expected === actual) return;
            var text = 'Assertion failed:\nExpected ' + describe(expected) + ',\ngot ' + describe(actual);
            test.fail(message !== undefined ? message + ' - ' + text : text);
        },
        neq: function (expected, actual, message) {
            if (expected !== actual) return;
            var text = 'Assertion failed:\nExpected something different to ' + describe(expected);
            test.fail(message !== undefined ? message + ' - ' + text : text);
        },
    };
    globalThis.test = test;

    if (fs.existsSync('/startup.js')) require('/startup.js');
})();
