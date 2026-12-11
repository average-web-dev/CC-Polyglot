<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# os

## EOL {#EOL}

```ts
import os from 'os';
import fs from 'fs';

fs.writeFileSync('/home/list.txt', ['coal', 'iron', 'gold'].join(os.EOL) + os.EOL);
```

## constants {#constants}

```ts
import os from 'os';

console.log(os.constants.signals.SIGTERM);   // 15
```

## hostname {#hostname}

```ts
import os from 'os';

console.log(`Hello from ${os.hostname()}!`);
```

## uptime {#uptime}

```ts
import os from 'os';

const minutes = Math.floor(os.uptime() / 60);
console.log(`Up for ${minutes} minutes.`);
```

## platform {#platform}

```ts
import os from 'os';

if (os.platform() === 'computercraft') console.log('Running in Minecraft.');
```

## type {#type}

```ts
import os from 'os';

console.log(`${os.type()} ${os.release()}`);
```

## release {#release}

```ts
import os from 'os';

console.log(`Release ${os.release()}`);
```

## version {#version}

```ts
import os from 'os';

console.log(os.version());
```

## arch {#arch}

```ts
import os from 'os';

console.log(os.arch());
```

## homedir {#homedir}

```ts
import os from 'os';
import path from 'path';

const notes = path.join(os.homedir(), 'notes.txt');
console.log(notes);
```

## tmpdir {#tmpdir}

```ts
import os from 'os';
import fs from 'fs';
import path from 'path';

const scratch = path.join(os.tmpdir(), `build-${process.pid}`);
fs.mkdirSync(scratch, { recursive: true });
```
