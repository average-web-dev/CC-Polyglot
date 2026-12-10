// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/async.ts — `async`: a generator as an async function, around the native `internal/async` (#62).
//
//   async.run(function* () { let ok = yield turtlePromises.dig(); … })

import native from 'internal/async';

export const run = native.run;

// The exports implement the module's public type (types/async.d.ts).
type Exports<T extends AsyncModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/async')>;
