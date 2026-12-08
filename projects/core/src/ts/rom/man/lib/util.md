# util

Node's `util` module: `import util from 'util'`.

- `format(fmt, ...args)`, `inspect(value, options?)`, `isDeepStrictEqual(a, b)`, `styleText(style, text)`.
- `promisify(fn)`, `callbackify(fn)`, `deprecate(fn, message, code?)`, `debuglog(section)` (`NODE_DEBUG`).
- `types` (`isPromise`, `isDate`, `isRegExp`, …), `parseEnv(text)`, `getSystemErrorName(errno)`, `aborted(signal)`.
- `TextEncoder`, `TextDecoder`, `MIMEType`, `stripVTControlCharacters(text)`, `inherits`.

## Command lines

`parseArgs({ args, options, allowPositionals })` is Node's parser. `defineCommand(definition)` describes a program's
command line once: options, positionals, subcommands and examples. Its `parse(argv)` returns typed arguments, prints
`--help` and reports mistakes (`prog: message`, exit code 2). A program that exports it as `command` gets Tab
completion, `--help` and its man page from it:

```
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'greet',
    description: 'Greet someone.',
    options: { loud: { short: 'l', description: 'Shout' } },
    positionals: [{ name: 'name', required: true }],
});

export function main(argv: string[]) {
    let args = command.parse(argv);
    let text = `Hello, ${args.positionals.name}!`;
    console.log(args.get('loud') ? text.toUpperCase() : text);
}
```

Option types: `boolean` (the default), `string`, `number`, `integer` (with `min` / `max`), or `choices`. Positionals
may be `required` or `variadic` (the last one). `complete` is `'file'`, `'directory'`, `'program'`, `'device'` or a
function `(partial, context) => string[]`.
