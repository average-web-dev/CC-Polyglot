// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/turtle.ts — `turtle`: moving, digging, placing, the inventory and the energy of a turtle, around the native
// `internal/turtle` (#62). Only on turtles: elsewhere `require('turtle')` fails with MODULE_NOT_FOUND. Every action
// blocks until the turtle has done it; `turtle/promises` returns promises instead.

import native from 'internal/turtle';

export const absorbEnergy = native.absorbEnergy;
export const attack = native.attack;
export const attackDown = native.attackDown;
export const attackUp = native.attackUp;
export const back = native.back;
export const compare = native.compare;
export const compareDown = native.compareDown;
export const compareTo = native.compareTo;
export const compareUp = native.compareUp;
export const detect = native.detect;
export const detectDown = native.detectDown;
export const detectUp = native.detectUp;
export const dig = native.dig;
export const digDown = native.digDown;
export const digUp = native.digUp;
export const down = native.down;
export const drop = native.drop;
export const dropDown = native.dropDown;
export const dropUp = native.dropUp;
export const equipLeft = native.equipLeft;
export const equipRight = native.equipRight;
export const forward = native.forward;
export const getChargeRate = native.getChargeRate;
export const getDischargeRate = native.getDischargeRate;
export const getEnergy = native.getEnergy;
export const getEnergyCapacity = native.getEnergyCapacity;
export const getEnergyPerMovement = native.getEnergyPerMovement;
export const getEquippedLeft = native.getEquippedLeft;
export const getEquippedRight = native.getEquippedRight;
export const getFacing = native.getFacing;
export const getItemCount = native.getItemCount;
export const getItemDetail = native.getItemDetail;
export const getItemSpace = native.getItemSpace;
export const getMaxChargeRate = native.getMaxChargeRate;
export const getMaxDischargeRate = native.getMaxDischargeRate;
export const getSelectedSlot = native.getSelectedSlot;
export const inspect = native.inspect;
export const inspectDown = native.inspectDown;
export const inspectUp = native.inspectUp;
export const isEnergyNeeded = native.isEnergyNeeded;
export const place = native.place;
export const placeDown = native.placeDown;
export const placeUp = native.placeUp;
export const refuel = native.refuel;
export const select = native.select;
export const setChargeRate = native.setChargeRate;
export const setDischargeRate = native.setDischargeRate;
export const suck = native.suck;
export const suckDown = native.suckDown;
export const suckUp = native.suckUp;
export const transferEnergy = native.transferEnergy;
export const transferTo = native.transferTo;
export const turnLeft = native.turnLeft;
export const turnRight = native.turnRight;
export const up = native.up;

// The exports implement the module's public type (types/turtle.d.ts).
type Exports<T extends TurtleModule> = T;
type _Exports = Exports<typeof import('/rom/lib/turtle')>;
