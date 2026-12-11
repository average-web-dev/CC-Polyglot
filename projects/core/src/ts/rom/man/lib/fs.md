# fs

Files and directories, with Node's `fs` API: `import fs from 'fs'`.

## Synchronous, callback and promise forms

The functions below are the native operations under their own names. The module offers each operation `x` three
ways, as Node does: `xSync(…)` blocks and returns the result (`readFileSync`, `mkdirSync`, …), `x(…, callback)` calls
`callback(err, result)` later, and `require('fs/promises')` has `x(…)` returning a promise. `readFileSync(path)`
returns a `Uint8Array`, with an encoding (`'utf8'`) a string. Errors carry Node's codes (`ENOENT`, `EEXIST`,
`EISDIR`, …).

The computer's extensions (`getDrive`: `hdd`, `rom` or the mount of a disk; `getFreeSpace`, `getCapacity`,
`isReadOnly`) keep their names.

## See also

`ls`, `cp`, `mv`, `rm`, `mkdir`, `cat`, the `path` module.
