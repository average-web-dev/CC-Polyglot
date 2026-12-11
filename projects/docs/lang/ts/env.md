<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# env

## get {#get}

```ts
import env from 'env';

const editor = env.get('EDITOR') ?? 'edit';
console.log(`Opening with ${editor}`);
```

## set {#set}

```ts
import env from 'env';

env.set('MINER_DEPTH', '32');   // programs started from now on see it
```

## unset {#unset}

```ts
import env from 'env';

env.unset('NODE_DEBUG');   // stop the debug output of util.debuglog
```

## has {#has}

```ts
import env from 'env';

if (!env.has('HOME')) env.set('HOME', '/home');
```

## all {#all}

```ts
import env from 'env';

for (const [name, value] of Object.entries(env.all()).sort()) console.log(`${name}=${value}`);
```
