---
module: devices/energy_storage
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# energy_storage

A block that holds energy: a battery, a machine or a block of another mod, on NeoForge and Fabric alike. Energy is
counted in FE (on Fabric, Tech Reborn Energy, the same unit). Energy moves between this storage and another device of
the computer, named by its id. The limits say whether the storage takes energy in and gives it out at all, and how
much one move would take or give right now.

## getEnergy {#getEnergy}

The energy stored, in FE.

## getEnergyCapacity {#getEnergyCapacity}

The most energy the storage can hold, in FE.

## getEnergyLimits {#getEnergyLimits}

What the storage allows: whether energy may go in and out at all, and how much one move would put in or take out now (as far as the room left and the energy stored allow).

## pushEnergy {#pushEnergy}

Moves energy from this storage to another energy storage of the computer, named by its id, at most a limit. Gives the energy moved. Fails when the other device stores no energy.

## pullEnergy {#pullEnergy}

Moves energy from another energy storage of the computer, named by its id, into this one, at most a limit. Gives the energy moved.

## EnergyLimits {#EnergyLimits}

What an energy storage allows now.

- `canInsert` (boolean): whether energy may go in at all.
- `canExtract` (boolean): whether energy may be taken out at all.
- `maxInsert` (number): how much energy one move would put in now, as far as the room left allows.
- `maxExtract` (number): how much energy one move would take out now, as far as the energy stored allows.
