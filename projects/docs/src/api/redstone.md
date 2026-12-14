---
module: redstone
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# redstone

The computer's redstone signals on its six sides (also as `rs`): plain signals, which are on or off, analogue
strengths from 0 to 15, and bundled cables, whose 16 channels are named by [dye](./color.md#Dye). A change of an input
is announced on the `system` bus as `redstone`. The module comes in a blocking and a promise flavour
(`redstone/promises`; Lua has the blocking one only, as the calls return at once). A dye is Minecraft's id (white 0 …
black 15) in every language: in Lua the channels are a table keyed by those numbers (`{ [14] = true }`), not a list.

## getSides {#getSides}

The six sides of the computer: top, bottom, left, right, front, back.

## setOutput {#setOutput}

Turns the signal of a side on (strength 15) or off.

## getOutput {#getOutput}

Whether the computer emits a signal on a side.

## getInput {#getInput}

Whether a signal comes in on a side.

## setAnalogOutput {#setAnalogOutput}

Sets the strength of the signal on a side, from 0 to 15.

## setAnalogueOutput {#setAnalogueOutput}

The same as `setAnalogOutput`.

## getAnalogOutput {#getAnalogOutput}

The strength of the signal the computer emits on a side.

## getAnalogueOutput {#getAnalogueOutput}

The same as `getAnalogOutput`.

## getAnalogInput {#getAnalogInput}

The strength of the signal that comes in on a side.

## getAnalogueInput {#getAnalogueInput}

The same as `getAnalogInput`.

## setBundledOutput {#setBundledOutput}

Turns channels of the bundled cable on a side on or off: the channels named change, the others stay as they are.

## setAllBundledOutput {#setAllBundledOutput}

Turns all 16 channels of the bundled cable on a side on or off.

## getBundledOutput {#getBundledOutput}

Which channels the computer turns on in the bundled cable on a side, by dye.

## getBundledInput {#getBundledInput}

Which channels are on in the bundled cable coming in on a side, by dye.
