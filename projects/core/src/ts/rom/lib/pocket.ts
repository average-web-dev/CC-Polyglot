// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/pocket.ts — `pocket`: the modules and action keys of a pocket computer, around the native `internal/pocket` (#62). Only on
// pocket computers: elsewhere `require('pocket')` fails with MODULE_NOT_FOUND.

import native from 'internal/pocket';

export const equipModule = native.equipModule;
export const getActions = native.getActions;
export const getEnergy = native.getEnergy;
export const getEnergyCapacity = native.getEnergyCapacity;
export const getFacing = native.getFacing;
export const getModules = native.getModules;
export const registerAction = native.registerAction;
export const unequipModule = native.unequipModule;
export const unregisterAction = native.unregisterAction;

// The exports implement the module's public type (types/pocket.d.ts).
type Exports<T extends PocketModule> = T;
type _Exports = Exports<typeof import('/rom/lib/pocket')>;
