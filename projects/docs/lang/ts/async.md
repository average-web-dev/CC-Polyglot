<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# async

## run {#run}

<!-- seed -->
```ts
import async from 'async';
import turtle from 'turtle/promises';

async.run(function* (): Generator<Promise<boolean>, boolean, boolean> {
    let dug = yield turtle.dig();
    return dug;
});
```
