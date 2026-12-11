<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# command

## getCommand {#getCommand}

```ts
import peripheral from 'peripheral';

const [block] = peripheral.find('command');
console.log(`The command block runs: ${block.getCommand()}`);
```

## setCommand {#setCommand}

```ts
import peripheral from 'peripheral';

const [block] = peripheral.find('command');
block.setCommand('time set day');
```

## runCommand {#runCommand}

```ts
import peripheral from 'peripheral';

const [block] = peripheral.find('command');
block.setCommand('weather clear');
if (!block.runCommand()) console.error('The command failed.');
```
