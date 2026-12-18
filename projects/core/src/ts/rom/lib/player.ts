// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/player.ts — `player`: the player carrying the pocket computer, around the native `internal/player`
// (#104 P5). Only on pocket computers: elsewhere `require('player')` fails with MODULE_NOT_FOUND.

import native from 'internal/player';

export const chargeItem = native.chargeItem;
export const clearGrid = native.clearGrid;
export const craft = native.craft;
export const dischargeItem = native.dischargeItem;
export const dropItem = native.dropItem;
export const fromGrid = native.fromGrid;
export const getContainerItemDetail = native.getContainerItemDetail;
export const getGrid = native.getGrid;
export const getHands = native.getHands;
export const getItemDetail = native.getItemDetail;
export const getState = native.getState;
export const inspect = native.inspect;
export const isAutoCharge = native.isAutoCharge;
export const list = native.list;
export const listContainer = native.listContainer;
export const moveItem = native.moveItem;
export const pullFromContainer = native.pullFromContainer;
export const pushToContainer = native.pushToContainer;
export const setAutoCharge = native.setAutoCharge;
export const size = native.size;
export const swapItems = native.swapItems;
export const toGrid = native.toGrid;
export const use = native.use;

// The exports implement the module's public type (types/player.d.ts).
type Exports<T extends PlayerModule> = T;
type _Exports = Exports<typeof import('/rom/lib/player')>;
