// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/async.ts — `async`: bridges blocking and promise-based code, around the native `internal/async` (#62).
//
//   async.run(function* () { let ok = yield turtlePromises.dig(); … })   a generator as an async function
//   async.unwrap(promise)                                                 block until it settles (outside async code)

import native from 'internal/async';

export const run = native.run;
export const unwrap = native.unwrap;

// The exports implement the module's public type (types/async.d.ts).
type Exports<T extends AsyncModule> = T;
type _Exports = Exports<typeof import('/rom/lib/async')>;
