---
module: devices/command
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# command

A command block next to the computer: its command can be read, changed and run.

## getCommand {#getCommand}

The command the block runs.

## setCommand {#setCommand}

Sets the block's command.

## runCommand {#runCommand}

Runs the command once. Fails with `ERR_COMMAND_FAILED` when the command failed.
