<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# A mining turtle
In this tutorial you program a turtle that digs a tunnel, brings what it finds back to a chest, remembers how far it
got when the server restarts, reports by radio, and takes orders from a pocket computer:

```sh
mine 64
mine
minewatch
minewatch home
```

You need a mining turtle (a turtle with hands and a pickaxe in one of them), some coal, a chest, and for steps 4 and 5 a wireless modem for the
turtle and a wireless pocket computer. [Turtles](../../guide/turtles) explains how to equip a turtle and how energy
works.

1. [First steps](first-steps): moving and digging, the three outcomes of an action, energy.
2. [A tunnel program](tunnel): `defineCommand`, the inventory, going back to unload.
3. [Knowing where it is](position): a job that survives a restart, GPS, the compass, a journal of finds.
4. [Reporting by radio](radio): `rednet` and a watcher on the pocket computer.
5. [Orders from afar](remote): `turtle/promises`, listening while working.

The [to-do list](../todo/) explains `defineCommand`, `storage` and `config`; the [furnace feeder](../furnace/) devices.
