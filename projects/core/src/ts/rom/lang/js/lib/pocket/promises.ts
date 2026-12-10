// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/pocket/promises.ts — `pocket/promises`: `pocket` returning promises, around the native
// `internal/pocket/promises`.

import native from 'internal/pocket/promises';

export const equipBack = native.equipBack;
export const getFacing = native.getFacing;
export const unequipBack = native.unequipBack;

// The exports implement the module's public type (types/pocket.d.ts).
type Exports<T extends PocketModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/pocket/promises')>;
