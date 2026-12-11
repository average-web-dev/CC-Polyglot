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


## DIR {#DIR}

```ts
import storage from 'storage';

console.log(storage.DIR);   // /var/lib: where relative names go
```

## StorageError {#StorageError}

```ts
import storage from 'storage';

try {
    storage.lock('farm', () => console.log('harvesting'), { timeout: 0 });
} catch (error) {
    if (error instanceof storage.StorageError) console.error(error.message);
}
```

## StorageError.code {#StorageError.code}

```ts
import storage from 'storage';

try {
    storage.open<number>('counter').get();
} catch (error) {
    if (error instanceof storage.StorageError && error.code === 'ERR_STORAGE_INVALID') console.error('the file is damaged');
}
```

## StorageError.path {#StorageError.path}

```ts
import storage from 'storage';

try {
    storage.lock('backup', () => {}, { timeout: 0 });
} catch (error) {
    if (error instanceof storage.StorageError) console.error(`locked: ${error.path}`);
}
```

## open {#open}

```ts
import storage from 'storage';

const position = storage.open<{ x: number; y: number; z: number }>('miner/position');
position.set({ x: 10, y: 40, z: -3 });
```

## journal {#journal}

```ts
import storage from 'storage';

const finds = storage.journal<{ ore: string; y: number }>('miner/finds', { json: true, limit: 1000 });
finds.append({ ore: 'minecraft:diamond_ore', y: -58 });
```

## lock {#lock}

```ts
import storage from 'storage';

// Only one program at a time may use the furnace array.
storage.lock('furnaces', () => {
    console.log('smelting');
});
```

## StoredValue.path {#StoredValue.path}

```ts
import storage from 'storage';

console.log(storage.open('miner/position').path);   // /var/lib/miner/position.json
```

## StoredValue.get {#StoredValue.get}

```ts
import storage from 'storage';

const runs = storage.open<number>('runs');
console.log(`run ${(runs.get() ?? 0) + 1}`);
```

## StoredValue.set {#StoredValue.set}

```ts
import storage from 'storage';

storage.open<string[]>('todo').set(['dig', 'smelt', 'craft']);
```

## StoredValue.update {#StoredValue.update}

```ts
import storage from 'storage';

const runs = storage.open<number>('runs');
runs.update((count) => (count ?? 0) + 1);   // safe when two programs count at once
```

## StoredValue.delete {#StoredValue.delete}

```ts
import storage from 'storage';

storage.open('miner/position').delete();   // the job is done
```

## StoredJournal.path {#StoredJournal.path}

```ts
import storage from 'storage';

console.log(storage.journal('door').path);   // /var/lib/door.log
```

## StoredJournal.limit {#StoredJournal.limit}

```ts
import storage from 'storage';

const log = storage.journal('door', { limit: 200 });
console.log(`keeps the newest ${log.limit} lines`);
```

## StoredJournal.append {#StoredJournal.append}

```ts
import storage from 'storage';

storage.journal('door').append(`${new Date().toISOString()} opened`);
```

## StoredJournal.read {#StoredJournal.read}

```ts
import storage from 'storage';

for (const line of storage.journal('door').read().slice(-5)) console.log(line);   // the last five
```

## StoredJournal.rewrite {#StoredJournal.rewrite}

```ts
import storage from 'storage';

const log = storage.journal('door');
log.rewrite(log.read().filter((line) => !line.includes('test')));
```

## StoredJournal.clear {#StoredJournal.clear}

```ts
import storage from 'storage';

storage.journal('door').clear();
```
