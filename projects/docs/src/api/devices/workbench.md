---
module: devices/workbench
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# workbench

A crafting table equipped on a turtle: it crafts from the recipe laid out in the turtle's inventory.

## craft {#craft}

Crafts from the items in the turtle's inventory, laid out as in a crafting grid, at most a number of times (64 at most; 0 only checks that there is a recipe). The result goes into the turtle's inventory. Fails with `ERR_TURTLE_NO_RECIPE` when no recipe matches.
