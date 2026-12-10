// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `async` — a generator function as an async function. ROM module /rom/lang/js/lib/async around the native `internal/async`
// (implemented by the engine's runtime).
//
// Every native module `x` has a promise flavour `require("x/promises")` with the same functions, each returning a
// Promise instead of blocking (Node-style `fooSync` + callback `foo` pairs become one promise-returning `foo`, as in
// Node's fs/promises). A blocking function blocks the whole process while it waits (no timer, listener or promise
// callback of it runs meanwhile), so async code uses the `/promises` forms.

interface AsyncModule {
    /**
     * Run a generator function as an async function — the plain-JS form of a TypeScript `async` function (it is
     * tslib's `__awaiter`). Each `yield`ed promise is awaited: `yield` evaluates to its value, or throws
     * its rejection reason. Other yielded values are passed back unchanged. Resolves with the generator's return
     * value, or rejects with the error it throws.
     *
     * ```js
     * async.run(function* () {
     *     var ok = yield require('turtle/promises').dig();
     *     return ok.success;
     * });
     * ```
     */
    run<T, A extends unknown[]>(fn: (...args: A) => Generator<unknown, T, any>, ...args: A): Promise<T>;
}

declare module "internal/async" { const async: AsyncModule; export = async; }
