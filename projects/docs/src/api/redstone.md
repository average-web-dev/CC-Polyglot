---
module: redstone
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# redstone

<!-- seed -->
The computer's redstone signals (also `rs`): `import redstone from 'redstone'`. Analogue strengths are 0-15; bundled
cables take and give `{ [dye]: on }` (dyes from `color.Dye`).

A change of an input queues a `redstone` event on the `system` bus.

## getSides {#getSides}

<!-- seed -->
Returns a table containing the six sides of the computer.

## setOutput {#setOutput}

<!-- seed -->
Turn the redstone signal of a specific side on or off.

## getOutput {#getOutput}

<!-- seed -->
Get the current redstone output of a specific side.

## getInput {#getInput}

<!-- seed -->
Get the current redstone input of a specific side.

## setAnalogOutput {#setAnalogOutput}

<!-- seed -->
Set the redstone signal strength for a specific side.

## setAnalogueOutput {#setAnalogueOutput}

<!-- seed -->
Set the redstone signal strength for a specific side.

## getAnalogOutput {#getAnalogOutput}

<!-- seed -->
Get the redstone output signal strength for a specific side.

## getAnalogueOutput {#getAnalogueOutput}

<!-- seed -->
Get the redstone output signal strength for a specific side.

## getAnalogInput {#getAnalogInput}

<!-- seed -->
Get the redstone input signal strength for a specific side.

## getAnalogueInput {#getAnalogueInput}

<!-- seed -->
Get the redstone input signal strength for a specific side.

## setBundledOutput {#setBundledOutput}

<!-- seed -->
Turn channels of the bundled cable output on a specific side on or off: the channels named in states change, the others stay as they are.

## setAllBundledOutput {#setAllBundledOutput}

<!-- seed -->
Turn all 16 channels of the bundled cable output on a specific side on or off.

## getBundledOutput {#getBundledOutput}

<!-- seed -->
Get the bundled cable output for a specific side.

## getBundledInput {#getBundledInput}

<!-- seed -->
Get the bundled cable input for a specific side.
