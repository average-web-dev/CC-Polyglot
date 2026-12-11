---
module: devices/fluid_storage
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fluid_storage

A block that holds fluids: a tank, a cauldron, a fluid tank of this mod or a block of another mod, on NeoForge and
Fabric alike. Amounts are in millibuckets (a bucket is 1000). Fluids move between this storage and another device of
the computer, named by its id; any amount moves. The limits say whether the storage takes fluids in and gives them
out at all, and how much one move would take or give right now.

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
