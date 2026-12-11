---
module: commands
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

Minecraft commands, on command computers only: running them, listing them, and reading blocks and entities of the
world. A command's result says whether it succeeded, its output as lines, and how many things it affected (nothing
when it could not run at all).

## exec {#exec}

Runs a command and gives its result, once it ran on the server's main thread.

## execAsync {#execAsync}

Starts a command and gives a task id at once; when it ran, the bus announces `task_complete` with that id and the
result `exec` would give.

## list {#list}

The commands the computer may run, or, after a path of words, what may follow it.

## getDimension {#getDimension}

The dimension the command computer is in, such as `minecraft:overworld`.

## getBlockPosition {#getBlockPosition}

Where the command computer is: x, y and z.

## getBlockInfos {#getBlockInfos}

The details of every block in a box between two corners (in a dimension, by default this one), at most 4096 blocks:
by ascending y, then z, then x. Fails when the box is outside the world or too large.

## getBlockInfo {#getBlockInfo}

The details of one block (in a dimension, by default this one): its name, state and tags, and its data. Fails when the
position is outside the world or not loaded.

## getEntities {#getEntities}

The details of every entity a [target selector](https://minecraft.wiki/w/Target_selectors) such as `@p` or `@a`
matches. Fails when the selector cannot be read.
