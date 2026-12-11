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

The tanks that hold fluid, by number: each fluid's name and amount.

## getTanks {#getTanks}

Every tank, empty ones included, in order: its fluid (or nothing), amount and capacity in millibuckets.

## getCapacity {#getCapacity}

The capacity of all tanks together, in millibuckets.

## getFluidLimits {#getFluidLimits}

What the storage allows for a fluid (by default that of its first tank that holds one): whether fluids may go in and out at all, and how much of the fluid one move would put in or take out now. Fails for a fluid that does not exist.

## pushFluid {#pushFluid}

Moves fluid from this storage to another fluid storage of the computer, named by its id: at most a limit, of one fluid or any. Gives the amount moved, in millibuckets. Fails when the other device stores no fluid.

## pullFluid {#pullFluid}

Moves fluid from another fluid storage of the computer, named by its id, into this one: at most a limit, of one fluid or any. Gives the amount moved.
