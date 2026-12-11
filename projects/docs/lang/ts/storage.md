<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# storage

## Introduction {#_intro}

```ts
import storage from 'storage';

const job = storage.open<{ step: number }>('myprog/job');   // /var/lib/myprog/job.json
job.get();                                       // the value, or undefined
job.set({ step: 3 });                            // replaced atomically
job.update((old) => ({ step: (old?.step ?? 0) + 1 }));   // under the lock
job.delete();

const log = storage.journal('/home/me/.myprog_history', { limit: 500 });
log.append('a line');
log.read();                                      // the newest 500, oldest first
```
