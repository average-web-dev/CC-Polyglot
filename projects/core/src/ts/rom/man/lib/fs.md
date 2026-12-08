# fs

Files and directories, with Node's `fs` API: `import fs from 'fs'`.

## Synchronous and callback functions

- `readFileSync(path, encoding?)` reads a file: a `Uint8Array`, or a string with an encoding (`'utf8'`).
- `writeFileSync(path, data)`, `appendFileSync(path, data)` write and append (strings or binary data).
- `existsSync(path)`, `statSync(path, { throwIfNoEntry? })`, `lstatSync`, `accessSync`, `realpathSync`.
- `readdirSync(path, { withFileTypes?, recursive? })` lists a directory.
- `mkdirSync(path, { recursive? })`, `rmSync(path, { recursive?, force? })`, `rmdirSync`, `unlinkSync`.
- `renameSync(from, to)`, `copyFileSync(from, to)`, `cpSync(from, to, { recursive? })`.

Every `xSync` function also exists as `x(…, callback)`, and `require('fs/promises')` has them returning promises.
Errors carry Node's codes (`ENOENT`, `EEXIST`, `EISDIR`, …).

## Computer extensions

- `getDrive(path)`: `hdd`, `rom` or the mount of a disk.
- `getFreeSpace(path)`, `getCapacity(path)`, `isReadOnly(path)`.

## See also

`ls`, `cp`, `mv`, `rm`, `mkdir`, `cat`, the `path` module.
