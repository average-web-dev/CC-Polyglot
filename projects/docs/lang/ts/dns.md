<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dns

## lookup {#lookup}

```ts
import dns from 'dns';

dns.lookup('lab-door', (error, address) => {
    if (error) console.error(`no computer is called lab-door: ${error.message}`);
    else console.log(`lab-door is computer ${address}`);
});
```

## resolve {#resolve}

```ts
import dns from 'dns';

const ids = await dns.resolve('storage', { all: true, timeout: 2 });   // every computer with that hostname
console.log(ids);
```

## promises {#promises}

```ts
import dns from 'dns';

const { address } = await dns.promises.lookup('lab-door');
console.log(`sending to computer ${address}`);
```
