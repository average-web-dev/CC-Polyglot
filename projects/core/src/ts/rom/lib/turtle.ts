// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/turtle.ts — `turtle`: moving, digging, placing, the inventory and the energy of a turtle, around the native
// `internal/turtle` (#62). Only on turtles: elsewhere `require('turtle')` fails with MODULE_NOT_FOUND. Every action
// blocks until the turtle has done it; `turtle/promises` returns promises instead.

import { validateInteger } from '/rom/lib/internal/validators';
import native from 'internal/turtle';
import system from 'system';
import { JAVA_INT_MAX } from '/rom/lib/internal/constants';

export const absorbEnergy = native.absorbEnergy;
export const attack = native.attack;
export const attackDown = native.attackDown;
export const attackUp = native.attackUp;
export const back = native.back;
export const burn = native.burn;
export const clearGrid = native.clearGrid;
export const compare = native.compare;
export const compareDown = native.compareDown;
export const compareTo = native.compareTo;
export const compareUp = native.compareUp;
export const craft = native.craft;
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
export const emptyBurner = native.emptyBurner;
export const equip = native.equip;
export const equipModule = native.equipModule;
export const fillBurner = native.fillBurner;
export const forward = native.forward;
export const fromGrid = native.fromGrid;
export const getBurner = native.getBurner;
export const getChargeRate = native.getChargeRate;
export const getDischargeRate = native.getDischargeRate;
export const getEnergy = native.getEnergy;
export const getEnergyCapacity = native.getEnergyCapacity;
export const getEnergyPerMovement = native.getEnergyPerMovement;
export const getFacing = native.getFacing;
export const getGrid = native.getGrid;
export const getHand = native.getHand;
export const getInventorySize = native.getInventorySize;
export const getItemCount = native.getItemCount;
export const getItemDetail = native.getItemDetail;
export const getItemSpace = native.getItemSpace;
export const getMaxChargeRate = native.getMaxChargeRate;
export const getMaxDischargeRate = native.getMaxDischargeRate;
export const getModules = native.getModules;
export const getSelectedSlot = native.getSelectedSlot;
export const hasCrafting = native.hasCrafting;
export const hasHands = native.hasHands;
export const inspect = native.inspect;
export const inspectDown = native.inspectDown;
export const inspectEntity = native.inspectEntity;
export const inspectEntityDown = native.inspectEntityDown;
export const inspectEntityUp = native.inspectEntityUp;
export const inspectUp = native.inspectUp;
export const isEnergyNeeded = native.isEnergyNeeded;
export const isMiningTool = native.isMiningTool;
export const isTool = native.isTool;
export const select = native.select;
export const setBurnerMode = native.setBurnerMode;
export const setChargeRate = native.setChargeRate;
export const setDischargeRate = native.setDischargeRate;
export const suck = native.suck;
export const suckDown = native.suckDown;
export const suckUp = native.suckUp;
export const toGrid = native.toGrid;
export const transferEnergy = native.transferEnergy;
export const transferTo = native.transferTo;
export const turnLeft = native.turnLeft;
export const turnRight = native.turnRight;
export const unequip = native.unequip;
export const unequipModule = native.unequipModule;
export const up = native.up;
export const use = native.use;
export const useDown = native.useDown;
export const useUp = native.useUp;

/** The natives take an int. */
const MAX_AMOUNT = JAVA_INT_MAX;

/** Ticks between two transfers (every one is limited by the server's charge / discharge rate). */
const ENERGY_PERIOD = 1;

/**
 * Pull energy from the block on `side` until `amount` FE arrived or nothing moves any more (the source is dry, the
 * turtle full or the rate 0). Returns the energy absorbed.
 */
export function absorbUntil(side: ComputerSide, amount: number): number {
    validateInteger(amount, 'amount', 0, MAX_AMOUNT);
    let total = 0;
    while (total < amount) {
        let moved = native.absorbEnergy(side, amount - total);
        if (moved === 0) break;
        total += moved;
        system.sleep(ENERGY_PERIOD);
    }
    return total;
}

/** Push energy into the block on `side` until `amount` FE arrived there or nothing moves any more. */
export function transferUntil(side: ComputerSide, amount: number): number {
    validateInteger(amount, 'amount', 0, MAX_AMOUNT);
    let total = 0;
    while (total < amount) {
        let moved = native.transferEnergy(side, amount - total);
        if (moved === 0) break;
        total += moved;
        system.sleep(ENERGY_PERIOD);
    }
    return total;
}

/** Fill the turtle's energy store from the block on `side`; returns the energy absorbed. */
export function chargeToFull(side: ComputerSide): number {
    return absorbUntil(side, native.getEnergyCapacity() - native.getEnergy());
}

/** Empty the turtle's energy store into the block on `side`; returns the energy transferred. */
export function drainEmpty(side: ComputerSide): number {
    return transferUntil(side, native.getEnergy());
}

// The exports implement the module's public type (types/turtle.d.ts).
type Exports<T extends TurtleModule> = T;
type _Exports = Exports<typeof import('/rom/lib/turtle')>;
