// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The init of every JS computer in the test world that has a label (ManagedComputers boots it as pid 0, after
// /rom/os/init installed the `process` and `console` globals), in place of the JS OS. It exposes the `test` API as a
// global with assertion helpers (declared in ../types/test.d.ts), runs the test program for this computer's label and
// reports the result through it. The program is imported as an ES module, so it may await at its top level.
const native = require('test') as {
    ok(marker?: string): void;
    fail(message: string): never;
    isFinished(): boolean;
    log(message: string): void;
    queueEvent(event: string): void;
    runFaultyTurtleCommand(message: string): boolean;
};

const describe = (value: unknown) => typeof value === 'string' ? JSON.stringify(value) : String(value);

const testApi: TestGlobal = {
    ok: marker => native.ok(marker),
    fail: message => native.fail(String(message)),
    isFinished: () => native.isFinished(),
    log: message => native.log(String(message)),
    queueEvent: event => native.queueEvent(String(event)),
    runFaultyTurtleCommand: message => native.runFaultyTurtleCommand(String(message)),
    assert(value: unknown, message?: string): asserts value {
        if (!value) testApi.fail(message !== undefined ? message : 'Assertion failed');
    },
    eq(expected, actual, message) {
        if (expected === actual) return;
        let text = 'Assertion failed:\nExpected ' + describe(expected) + ',\ngot ' + describe(actual);
        testApi.fail(message !== undefined ? message + ' - ' + text : text);
    },
    neq(expected, actual, message) {
        if (expected !== actual) return;
        let text = 'Assertion failed:\nExpected something different to ' + describe(expected);
        testApi.fail(message !== undefined ? message + ' - ' + text : text);
    },
};
(globalThis as { test?: TestGlobal }).test = testApi;

(function () {
    let system = require('system');
    let fs = require('fs');

    let label = system.getComputerLabel();
    if (label == null) return test.fail('Label a computer to use it.');

    // Booted again after its test passed or failed (its chunk was loaded again): the test is not run twice.
    if (test.isFinished()) return;

    let path = '/tests/' + label + '.js';
    let lua = '/tests/' + label + '.lua';

    const failed = (e: unknown) => test.fail(e != null && (e as Error).message !== undefined ? (e as Error).message : String(e));
    const passed = () => {
        console.log('Run ' + label);
        test.ok();
    };

    if (fs.existsSync(path)) {
        import(path).then(passed, failed);
    } else if (fs.existsSync(lua)) {
        // A Lua test program runs as a child: it passes when it exits with 0, its error output is the failure.
        let child = require('child_process').spawn(lua, [], { stdio: ['ignore', 'inherit', 'pipe'] });
        let errors = '';
        child.stderr!.on('data', (chunk: string) => { errors += chunk; });
        child.on('close', (code: number | null) => {
            if (code === 0) passed();
            else failed(errors !== '' ? errors.trimEnd() : lua + ' exited with ' + code);
        });
    }
    // Not every computer in a test structure runs a test program: those without one just stay idle.
})();

export {};
