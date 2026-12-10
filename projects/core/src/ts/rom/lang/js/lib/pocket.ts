// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/pocket.ts — `pocket`: the upgrade of a pocket computer, around the native `internal/pocket` (#62). Only on
// pocket computers: elsewhere `require('pocket')` fails with MODULE_NOT_FOUND.

import native from 'internal/pocket';

export const equipBack = native.equipBack;
export const getFacing = native.getFacing;
export const unequipBack = native.unequipBack;

// The exports implement the module's public type (types/pocket.d.ts).
type Exports<T extends PocketModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/pocket')>;
