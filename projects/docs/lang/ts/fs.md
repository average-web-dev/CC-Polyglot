<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fs

## access {#access}

```ts
import fs from 'fs';

try {
    fs.accessSync('/disk/startup.js', fs.constants.R_OK);
    console.log('The disk has a startup file.');
} catch {
    console.log('No startup file on the disk.');
}
```

## appendFile {#appendFile}

```ts
import fs from 'fs';

fs.appendFileSync('/var/log/door.log', `${new Date().toISOString()} opened\n`);
```

## copyFile {#copyFile}

```ts
import fs from 'fs';

// Fails with EEXIST instead of overwriting an existing backup.
fs.copyFileSync('/etc/hosts', '/disk/hosts.bak', fs.constants.COPYFILE_EXCL);
```

## cp {#cp}

```ts
import fs from 'fs/promises';

await fs.cp('/home/projects', '/disk/projects', { recursive: true });
console.log('Backed up to the disk.');
```

## exists {#exists}

```ts
import fs from 'fs';

if (!fs.existsSync('/etc/miner.json')) fs.writeFileSync('/etc/miner.json', '{ "depth": 32 }');
```

## lstat {#lstat}

```ts
import fs from 'fs';

// A computer has no links, so lstat gives what stat gives.
const stats = fs.lstatSync('/rom');
console.log(stats.isDirectory(), stats.readOnly);   // true true
```

## mkdir {#mkdir}

```ts
import fs from 'fs';

fs.mkdirSync('/home/logs/2026', { recursive: true });   // creates /home/logs too
```

## readdir {#readdir}

```ts
import fs from 'fs';

for (const entry of fs.readdirSync('/home', { withFileTypes: true })) {
    console.log(entry.isDirectory() ? `${entry.name}/` : entry.name);
}
```

## readFile {#readFile}

```ts
import fs from 'fs';
import fsPromises from 'fs/promises';

const text = fs.readFileSync('/rom/motd.txt', 'utf8');       // text
const bytes = fs.readFileSync('/home/song.dfpwm');          // a Uint8Array

fs.readFile('/etc/hostname', 'utf8', (err, name) => {
    if (err) console.error(err.message);
    else console.log(`I am ${name.trim()}`);
});

const config = JSON.parse(await fsPromises.readFile('/etc/miner.json', 'utf8'));
console.log(text.length, bytes.length, config);
```

## realpath {#realpath}

```ts
import fs from 'fs';

console.log(fs.realpathSync('../rom/./bin'));   // "/rom/bin", run in /home
```

## rename {#rename}

```ts
import fs from 'fs';

// Keep the previous log as log.1.
fs.renameSync('/var/log/door.log', '/var/log/door.log.1');
```

## rm {#rm}

```ts
import fs from 'fs';

fs.rmSync('/tmp/build', { recursive: true, force: true });   // no error if it is not there
```

## rmdir {#rmdir}

```ts
import fs from 'fs';

fs.rmdirSync('/home/empty');   // fails with ENOTEMPTY if anything is left in it
```

## stat {#stat}

```ts
import fs from 'fs';

const stats = fs.statSync('/home/notes.txt', { throwIfNoEntry: false });
if (stats === undefined) console.log('No notes yet.');
else console.log(`${stats.size} bytes, changed ${new Date(stats.mtimeMs).toLocaleString()}`);
```

## unlink {#unlink}

```ts
import fs from 'fs';

fs.unlinkSync('/home/old.lua');
```

## writeFile {#writeFile}

```ts
import fs from 'fs';
import fsPromises from 'fs/promises';

fs.writeFileSync('/etc/miner.json', JSON.stringify({ depth: 32 }, null, 2));
fs.writeFileSync('/home/raw.bin', new Uint8Array([0x43, 0x43]));
await fsPromises.writeFile('/home/hello.txt', 'Hello!\n', { flag: 'a' });   // append
```

## getDrive {#getDrive}

```ts
import fs from 'fs';

console.log(fs.getDrive('/home'));        // "hdd"
console.log(fs.getDrive('/rom'));         // "rom"
```

## getFreeSpace {#getFreeSpace}

```ts
import fs from 'fs';

const free = fs.getFreeSpace('/disk');
if (free !== 'unlimited' && free < 1024) console.log('The disk is almost full.');
```

## getCapacity {#getCapacity}

```ts
import fs from 'fs';

const capacity = fs.getCapacity('/home');
if (capacity !== null) console.log(`${Math.round(capacity / 1024)} KiB in all`);
```

## isReadOnly {#isReadOnly}

```ts
import fs from 'fs';

if (fs.isReadOnly('/disk')) console.log('The disk is write-protected.');
```

## constants {#constants}

```ts
import fs from 'fs';

fs.accessSync('/home', fs.constants.R_OK | fs.constants.W_OK);
fs.copyFileSync('a.txt', 'b.txt', fs.constants.COPYFILE_EXCL);
```

## F_OK {#F_OK}

```ts
import fs from 'fs';

fs.accessSync('/etc/hosts', fs.F_OK);   // throws ENOENT if it does not exist
```

## R_OK {#R_OK}

```ts
import fs from 'fs';

fs.accessSync('/rom/motd.txt', fs.R_OK);
```

## W_OK {#W_OK}

```ts
import fs from 'fs';

try {
    fs.accessSync('/rom', fs.W_OK);
} catch (e) {
    console.log((e as { code: string }).code);   // "EROFS"
}
```

## X_OK {#X_OK}

```ts
import fs from 'fs';

fs.accessSync('/rom/os/bin/ls.js', fs.X_OK);
```
