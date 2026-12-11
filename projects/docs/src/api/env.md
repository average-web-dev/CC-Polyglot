---
module: env
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# env

<!-- seed -->
The program's environment variables (also `process.env`): `get(name)`, `set(name, value)`, `unset(name)`, `has(name)`,
`all()`. `PATH` lists the directories the shell searches for programs.

## get {#get}

<!-- seed -->
Get a variable's value, or `null` if it is not set.

## set {#set}

<!-- seed -->
Set (or overwrite) a variable.

## unset {#unset}

<!-- seed -->
Remove a variable.

## has {#has}

<!-- seed -->
Whether a variable is set.

## all {#all}

<!-- seed -->
A shallow copy of every variable, for listing/iteration.
