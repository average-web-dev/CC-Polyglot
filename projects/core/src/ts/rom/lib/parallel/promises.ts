// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/parallel/promises.ts — `parallel/promises`: `parallel` returning promises, around the native
// `internal/parallel/promises`.

import native from 'internal/parallel/promises';

export const spawn = native.spawn;
export const waitForAny = native.waitForAny;
export const waitForAll = native.waitForAll;
export const waitForN = native.waitForN;

// The exports implement the module's public type (types/parallel.d.ts).
type Exports<T extends ParallelPromisesModule> = T;
type _Exports = Exports<typeof import('/rom/lib/parallel/promises')>;
