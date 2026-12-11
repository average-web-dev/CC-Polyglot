---
module: env
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# env

The program's environment variables, the same as the process's environment. A child program gets a copy. `PATH`
lists the directories the shell searches for programs.

## get {#get}

A variable's value, or nothing when it is not set.

## set {#set}

Sets a variable, replacing its value.

## unset {#unset}

Removes a variable.

## has {#has}

Whether a variable is set.

## all {#all}

A copy of every variable, to list them.
