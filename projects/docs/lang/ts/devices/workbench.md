<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# workbench

## craft {#craft}

```ts
import peripheral from 'peripheral';

// A crafty turtle: sticks in its inventory as a recipe, then craft.
const [table] = peripheral.find('workbench');
if (!table.craft(4)) console.log('Nothing to craft.');
```
