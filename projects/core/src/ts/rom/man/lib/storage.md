# storage

Program state that survives restarts: `import storage from 'storage'` (or `storage/promises`, the same with
promises).

```
const job = storage.open('myprog/job');          // /var/lib/myprog/job.json
job.get();                                       // the value, or undefined
job.set({ step: 3 });                            // replaced atomically
job.update((old) => ({ step: (old?.step ?? 0) + 1 }));   // under the lock
job.delete();

const log = storage.journal('/home/me/.myprog_history', { limit: 500 });
log.append('a line');
log.read();                                      // the newest 500, oldest first
```

A relative name is a file under `/var/lib` (`.json` for values, `.log` for journals); an absolute path is used as it
is. Values are JSON (`{ indent: 2 }` for a file people edit by hand).

## Crash safety

`set` writes the new JSON to `.<file>.tmp` next to the file and renames it over the file. A restart at any moment
leaves the old or the new value: `get` falls back to the replacement when the file is missing or damaged. A damaged
file with nothing to fall back to throws `ERR_STORAGE_INVALID` rather than being replaced silently.

A journal appends one line per entry (text, or JSON with `{ json: true }`; a line cut short by a restart is left out).
With a `limit`, `read` returns the newest entries and an append cuts the file back once it is 25 % over the limit.

## Two processes

`update`, `storage.lock(name, fn)` and the journal's writes take a lock: a file `.<file>.lock` naming the holding
process. A lock whose process has ended (also across a reboot) is free; otherwise callers wait (`{ timeout }`, default
10 s) and then fail with `ERR_STORAGE_LOCKED`. `set` takes no lock: of two processes writing, the last one wins. In
`storage/promises`, a `lock` callback must not `update` the same value: it would wait for itself.

## See also

`config` (typed settings in `/etc`), `fs`.
