---
title: Writing programs
description: "How a program is put together: arguments, output and input, events, and how it ends."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Writing programs
A program is a JavaScript file that the shell runs. It works like a script for Node.js: the code at the top level of
the file runs, and the program ends once there is nothing left to do.

## Arguments
`process.argv` holds the command line: `process.argv[0]` is `'bash'`, `process.argv[1]` the program's path, the rest are
the arguments. Instead of top-level code, a program may also export a function `main`, which the shell calls with the
arguments and the working directory:

```ts
export function main(args: string[], cwd: string): void {
    console.log(`${args.length} arguments, run in ${cwd}`);
}
```

```lua
local function main(args, cwd)
    print(#args .. ' arguments, run in ' .. cwd)
end

return { main = main }
```

For anything beyond a word or two, describe the command line with `defineCommand` from the `util` module. The shell then
knows the program's options: <kbd>Tab</kbd> completes them, `--help` and `man` describe them, and wrong usage gets a
clear error.

```ts
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'greet',
    description: 'Greet someone, as often as you like.',
    options: { times: { short: 'n', type: 'integer', min: 1, description: 'How often' } },
    positionals: [{ name: 'name', required: true }],
    examples: ['greet Steve', 'greet -n 3 Alex'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    for (let i = 0; i < (args.get('times') ?? 1); i++) console.log(`Hello, ${args.positionals.name}!`);
}
```

## Output and input
`console.log` and `console.error` write lines, `process.stdout.write` writes text as it is. For colours, the cursor and
drawing on the screen, use the `term` module.

To ask the user something, the `readline` module waits for a line:

```ts
import readline from 'readline';

let rl = readline.createInterface({ input: process.stdin, output: process.stdout });
let name = rl.question('What is your name? ');
rl.close();
console.log(`Hello, ${name}!`);
```

`question` without a callback waits until the line is typed; `readline/promises` has the same with a promise.

A program's output does not have to go to the screen: the shell can send it to a file (`greet Steve > greeting.txt`) or
to another program (`greet Steve | wc -w`), and `process.stdout.isTTY` tells which.

## Events
Things happen while a program runs: a key is pressed, a redstone signal changes, a timer fires, a message arrives. As in
Node.js, a program reacts to them with listeners, and the event that comes next calls them:

```ts
import system from 'system';

system.on('redstone', (side, strength) => {
    console.log(`Redstone on ${side}: ${strength}`);
});

setInterval(() => console.log('still here'), 5000);
```

```lua
local system = require('system')
local timer = require('timer')

system.on('redstone', function(side, strength)
    print('Redstone on ' .. side .. ': ' .. strength)
end)

timer.every(5000, function() print('still here') end)
```

A program keeps running while it has something to wait for: a timer (`setTimeout`, `setInterval`), the keyboard
(a listener on `process.stdin`), a pending operation of a `/promises` module, a playing sound. Listeners of
`system.on` alone do not count, so a program that only listens to events waits for a promise that never settles at its
end: `await new Promise(() => {});`.

## Ending
A program ends when there is nothing left to wait for, or when it calls `process.exit(code)`, from anywhere. Its exit code
(`process.exitCode`, 0 by default) tells the shell whether it worked. An error that the program does not catch ends it
with code 1 and is printed. <kbd>Ctrl</kbd>+<kbd>C</kbd> ends a program too (the signal `SIGINT`; a program may catch it
with `process.on('SIGINT', …)`).

The computer cleans up after a program: its listeners and timers go away, and the screen gets back the modes it set
(raw keyboard, mouse reports, the alternate screen). Work of its own, such as saving a file, goes into
`process.on('exit', …)`, which runs however the program ends.

## Blocking and waiting
Most functions of the computer *block*: `turtle.forward()` returns when the turtle has moved, `fs.readFileSync` when the
file is read. While a program waits, other programs on the computer go on. The `/promises` modules
(`turtle/promises`, `fs/promises`, …) return promises instead, so a program can wait for several things at once with
`await`. See [Modules](modules.md#blocking-and-promises).

## More
- `man` on the computer: `man process`, `man console`, `man readline`, `man term`, `man util`.
- [Writing fast programs](fast-programs.md): what costs time, and how to avoid it.
- [Writing programs in your editor](editor.md): TypeScript, types and documentation in VS Code and other editors.
