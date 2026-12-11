<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# A furnace feeder
In this tutorial you build `furnaced`, a program that keeps a row of furnaces busy: it takes ores and fuel from a
chest, puts them into the furnaces, brings the results back, shows how things stand on a monitor, and runs as a
service, so it starts again with the computer.

You need a computer, a chest, a few furnaces, wired modems and network cable, and a monitor for step 4. Connect the
chest and the furnaces to the computer with wired modems and cable, and turn each modem on with a right click: it then
shows the device's id in the chat (`minecraft:chest_0`).

1. [Finding the devices](devices): `peripheral.find`, device ids, slots.
2. [Moving items](moving): `pushItems` / `pullItems`, a round every few seconds.
3. [Devices that come and go](robust): `attach` / `detach`, errors that do not end the program.
4. [A status monitor](monitor): drawing on a monitor with `Term`.
5. [Running as a service](service): `systemctl`, the log, starting with the computer.
6. [Settings that change](config): `config` and its `change` event.

The [to-do list](../todo/) explains programs, files and timers from the start; this tutorial takes them as known.
