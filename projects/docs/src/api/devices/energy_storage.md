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

<!-- seed -->
Get the energy of this block.

## getEnergyCapacity {#getEnergyCapacity}

<!-- seed -->
Get the maximum amount of energy this block can store.

## getEnergyLimits {#getEnergyLimits}

<!-- seed -->
Get what this storage allows: whether energy may go in and out at all, and how much one transfer would move right now (as far as the free space and the stored energy allow).

## pushEnergy {#pushEnergy}

<!-- seed -->
Move energy from this storage to another connected one.

## pullEnergy {#pullEnergy}

<!-- seed -->
Move energy from another connected storage into this one.
