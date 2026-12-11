# snbt

Minecraft's stringified NBT, the text `data get` prints and commands such as `/give` and `/summon` take:
`import * as snbt from 'snbt'`. It reads and writes it as Minecraft 1.21.1 does.

- `parse(text)` reads a compound, list, array, string or number. The values are those of the `nbt` in the item and
  block details: every number is a number (a long beyond 2^53 loses precision), byte / int / long arrays and lists
  are arrays, compounds plain objects, `true` / `false` the bytes 1 / 0. A word that is no number, or a number out of
  its type's range (`128b`), is a string, as in Minecraft. Text Minecraft rejects (a list of mixed types, a missing
  `:`) throws a `SyntaxError` with the code `ERR_SNBT_SYNTAX` and the `position`.
- `stringify(value)` writes a value back: objects as compounds, arrays as lists of one type (numbers all as ints,
  longs or doubles), strings quoted, booleans as bytes, bigints as longs, `Uint8Array` / `Int32Array` /
  `BigInt64Array` as byte / int / long arrays.

Reading and writing again keeps the values, not the types: `stringify(parse(text))` writes whole numbers as ints (or
longs) and other numbers as doubles, and arrays as lists. Where the game needs a certain type, write that part by
hand.

```js
import commands from 'commands';
import * as snbt from 'snbt';

let { stdout } = commands.exec('data get block ~ ~-1 ~ Items');
let items = snbt.parse(stdout.slice(stdout.indexOf(': ') + 2));
```

## See also

`commands`.
