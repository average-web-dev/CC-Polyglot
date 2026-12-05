// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/parallel.ts — `parallel`: green threads with structured concurrency, around the native `internal/parallel`
// (#62). `spawn` starts a thread and returns at once; `waitForAll` / `waitForAny` / `waitForN` run tasks as threads and
// block until they are done (the losers of a race are stopped). `parallel/promises` returns promises instead.

import native from 'internal/parallel';

export const spawn = native.spawn;
export const waitForAny = native.waitForAny;
export const waitForAll = native.waitForAll;
export const waitForN = native.waitForN;

// The exports implement the module's public type (types/parallel.d.ts).
type Exports<T extends ParallelModule> = T;
type _Exports = Exports<typeof import('/rom/lib/parallel')>;
