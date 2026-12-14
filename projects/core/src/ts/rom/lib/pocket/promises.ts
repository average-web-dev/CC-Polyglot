// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/pocket/promises.ts — `pocket/promises`: `pocket` returning promises, around the native
// `internal/pocket/promises`.

import native from 'internal/pocket/promises';

export const equip = native.equip;
export const getActions = native.getActions;
export const getEnergy = native.getEnergy;
export const getEnergyCapacity = native.getEnergyCapacity;
export const getFacing = native.getFacing;
export const inspect = native.inspect;
export const registerAction = native.registerAction;
export const unequip = native.unequip;
export const unregisterAction = native.unregisterAction;

// The exports implement the module's public type (types/pocket.d.ts).
type Exports<T extends PocketModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lib/pocket/promises')>;
