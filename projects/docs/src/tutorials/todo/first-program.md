<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 1. The first program
A program is a file that the shell runs. Open a new one with `edit todo.js` (`edit todo.lua` in Lua) and type:

```ts
export function main(args: string[]): void {
    if (args.length === 0) {
        console.error('usage: todo <text>');
        process.exitCode = 2;
        return;
    }
    console.log(`Noted: ${args.join(' ')}`);
}
```

```lua
local function main(args)
    if #args == 0 then
        process.stderr:write('usage: todo <text>\n')
        process.exitCode = 2
        return
    end
    print('Noted: ' .. table.concat(args, ' '))
end

return { main = main }
```

Save with <kbd>Ctrl</kbd>+<kbd>S</kbd>, leave with <kbd>Ctrl</kbd>+<kbd>Q</kbd>, and run it:

```sh
./todo.js Mine some iron
```

The shell splits the command line into words and calls `main` with the words after the program's name:
`['Mine', 'some', 'iron']`. The program prints `Noted: Mine some iron` and ends, because it has nothing left to do.

Without words, it prints how to use it on the error output and sets its **exit code** to 2. The exit code tells the
shell whether a program worked: 0 (the default) means it did, anything else that it did not. Try
`./todo.js && echo worked` and `./todo.js; echo $?`: the shell runs `echo worked` only after a success, and `$?` is the
last exit code. By custom, 2 means "used wrongly" and 1 "something went wrong".

`main` is not the only way to write a program: code at the top level of the file runs too, and `process.argv` has the
whole command line. A `main` keeps the program's start in one place, and later steps build on it.

## What you learnt
- A program is a file; the shell calls its `main` with the arguments (an array in JavaScript, a table in Lua).
- `console.log` (`print` in Lua) writes to the screen, `console.error` (`process.stderr:write`) to the error output.
- [`process.exitCode`](../../api/process#exitCode) tells the shell how it went.

Next: [keeping the list in a file](files).
