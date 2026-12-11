---
module: devices/fluid_storage
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fluid_storage

<!-- seed -->

## tanks {#tanks}

<!-- seed -->
Get all "tanks" in this fluid storage.

## getTanks {#getTanks}

<!-- seed -->
Get every tank of this fluid storage, empty ones included, in order (the first entry is tank 1 of tanks).

## getCapacity {#getCapacity}

<!-- seed -->
Get the capacity of all tanks together.

## getFluidLimits {#getFluidLimits}

<!-- seed -->
Get what this storage allows for a fluid: whether fluids may go in and out at all, and how much of the fluid one transfer would move right now.

## pushFluid {#pushFluid}

<!-- seed -->
Move a fluid from one fluid container to another connected one.

## pullFluid {#pullFluid}

<!-- seed -->
Move a fluid from a connected fluid container into this one.
