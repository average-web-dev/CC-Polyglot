---
module: devices/energy_storage
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# energy_storage

<!-- seed -->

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
