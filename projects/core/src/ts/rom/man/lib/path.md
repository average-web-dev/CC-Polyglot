# path

Node's POSIX `path` module: `import path from 'path'`.

- `join(...parts)`, `resolve(...parts)` (against the working directory), `normalize(p)`, `relative(from, to)`.
- `dirname(p)`, `basename(p, ext?)`, `extname(p)`, `isAbsolute(p)`.
- `parse(p)` / `format(parts)`: `{ root, dir, base, name, ext }`.
- `sep` is `/`, `delimiter` is `:`.
