# @cc-polyglot/types

TypeScript declarations for [CC: Polyglot](https://github.com/average-web-dev/CC-Polyglot), the Minecraft mod whose
computers and turtles run JavaScript on GraalJS. With this package, an editor (VS Code, WebStorm, …) type-checks a
program written outside the game and shows the documentation of every function on hover.

The package's version is the mod's version: install the one that matches the mod on your server.

## Use

```sh
npm i -D @cc-polyglot/types typescript
```

`tsconfig.json`:

```json
{
  "extends": "@cc-polyglot/types/tsconfig.json",
  "include": ["src"]
}
```

The base config has the compiler settings of the mod's own ROM (`module: preserve`, `esModuleInterop`,
`isolatedModules`, `strict`, the ES2024 library without DOM) and lists this package in `types`. If you write your own
config instead, add `"types": ["@cc-polyglot/types"]`: a scoped package is not picked up on its own like an
`@types/…` package. Listing `types` also keeps `@types/node` out, whose `Buffer`, `require` and `process` would not
match the computer's.

Then every module and global of a computer is typed:

```ts
import fs from 'fs';
import { readFile } from 'fs/promises';
import turtle from 'turtle';
import system from 'system';

export async function main(args: string[]): Promise<void> {
    let text = fs.readFileSync('/etc/hostname', 'utf8');
    turtle.forward();
    system.on('redstone', () => console.log('changed'));
    let data = await fetch('https://example.com').then((r) => r.text());
}
```

`require('fs')`, `require('turtle/promises')` and the `/promises` flavour of every module are typed as well.

## Device modules

`turtle`, `pocket` and `commands` exist only on their device (a turtle, a pocket computer, a command computer). They
are always typed; on another device `import` / `require` of them throws an error with code `MODULE_NOT_FOUND`. A
program meant for any device loads them only where they exist:

```ts
let turtle: typeof import('turtle') | undefined;
try {
    turtle = require('turtle');
} catch {
    turtle = undefined;
}
```

## Internal modules

The package also types the native `internal/…` modules (`internal/fs`, `internal/turtle`, …), because the public types
build on them. They are the mod's internals and may change between versions: use the public modules (`fs`,
`turtle`, …).

## Running the program

`tsc` (with the base config) writes JavaScript the computer runs as it is: native ES modules, modern syntax. Copy the
output into the computer's folder in the world save (`<world>/cc_polyglot/computer/<id>/`) and run it from the shell.

## License

MPL-2.0, like the mod.
