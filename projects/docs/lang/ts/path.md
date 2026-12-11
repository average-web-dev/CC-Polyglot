<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# path

## sep {#sep}

```ts
import path from 'path';

const parts = '/home/me/notes.txt'.split(path.sep);   // ['', 'home', 'me', 'notes.txt']
console.log(parts);
```

## delimiter {#delimiter}

```ts
import path from 'path';

for (const dir of (process.env.PATH ?? '').split(path.delimiter)) console.log(dir);
```

## posix {#posix}

```ts
import path from 'path';

console.log(path.posix === path);   // true: paths are always POSIX paths
```

## normalize {#normalize}

```ts
import path from 'path';

console.log(path.normalize('/home//me/../you/./notes.txt'));   // "/home/you/notes.txt"
```

## isAbsolute {#isAbsolute}

```ts
import path from 'path';

const file = process.argv[2] ?? 'notes.txt';
console.log(path.isAbsolute(file) ? file : path.join(process.cwd(), file));
```

## join {#join}

```ts
import path from 'path';

console.log(path.join('/home', 'me', '..', 'logs', 'today.log'));   // "/home/logs/today.log"
```

## resolve {#resolve}

```ts
import path from 'path';

// Run in /home/me: relative parts start from the working directory.
console.log(path.resolve('notes.txt'));            // "/home/me/notes.txt"
console.log(path.resolve('/etc', 'hosts'));        // "/etc/hosts"
```

## relative {#relative}

```ts
import path from 'path';

console.log(path.relative('/home/me/projects', '/home/me/notes.txt'));   // "../notes.txt"
```

## dirname {#dirname}

```ts
import path from 'path';

console.log(path.dirname('/home/me/notes.txt'));   // "/home/me"
```

## basename {#basename}

```ts
import path from 'path';

console.log(path.basename('/home/me/notes.txt'));          // "notes.txt"
console.log(path.basename('/home/me/notes.txt', '.txt'));  // "notes"
```

## extname {#extname}

```ts
import path from 'path';

const file = '/home/me/miner.ts';
if (path.extname(file) === '.ts') console.log('A TypeScript file.');
```

## parse {#parse}

```ts
import path from 'path';

const { dir, name, ext } = path.parse('/home/me/notes.txt');
console.log(dir, name, ext);   // "/home/me" "notes" ".txt"
```

## format {#format}

```ts
import path from 'path';

console.log(path.format({ dir: '/home/me', name: 'notes', ext: '.bak' }));   // "/home/me/notes.bak"
```

## toNamespacedPath {#toNamespacedPath}

```ts
import path from 'path';

console.log(path.toNamespacedPath('/home/me'));   // "/home/me": only Windows has namespaced paths
```
