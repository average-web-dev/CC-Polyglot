---
module: async
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# async

Runs a generator function as an async function, for code without `async` and `await`. Programs written in TypeScript,
and modules that wait at their top level, have these natively. Every native module also has a promise flavour.

## run {#run}

Runs a generator function as an async function: every promise it yields is awaited, and the yield gives its value or
fails with its reason; other values are given back as they are. Gives a promise of the generator's result, or of the
error it fails with.
