---
module: commands
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

<!-- seed -->
Minecraft commands (only on command computers): `import commands from 'commands'`. `exec(command)` runs a command
and returns `{ success, output, affected }`; `list(...path)` lists the commands and what may follow a path.

## exec {#exec}

<!-- seed -->
Execute a specific command.

## execAsync {#execAsync}

<!-- seed -->
Asynchronously execute a command.

## list {#list}

<!-- seed -->
List all available commands which the computer has permission to execute.

## getDimension {#getDimension}

<!-- seed -->
Get the name of the dimension the current command computer is in, such as minecraft:overworld.

## getBlockPosition {#getBlockPosition}

<!-- seed -->
Get the position of the current command computer.

## getBlockInfos {#getBlockInfos}

<!-- seed -->
Get information about a range of blocks.

## getBlockInfo {#getBlockInfo}

<!-- seed -->
Get some basic information about a block.

## getEntities {#getEntities}

<!-- seed -->
Get all entities matching the given selector.
