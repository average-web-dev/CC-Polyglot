<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 2. Keeping the list in a file
A to-do list has to outlast the program. This step keeps it in a text file in your home directory, one task per line:

```txt
[x] Mine some iron
[ ] Build a furnace
```

The program now knows three commands: `add <text>` adds a task, `list` (or nothing) shows them, `done <n>` ticks one
off.

```ts
import fs from 'fs';
import os from 'os';
import path from 'path';
import util from 'util';

// One task per line: "[ ] Build a furnace", or "[x] Mine some iron" once it is done.
const FILE = path.join(os.homedir(), '.todo');

interface Task {
    done: boolean;
    text: string;
}

function load(): Task[] {
    let text: string;
    try {
        text = fs.readFileSync(FILE, 'utf8');
    } catch (err) {
        if ((err as { code?: string }).code === 'ENOENT') return [];   // the first run: no list yet
        throw err;
    }
    return text.split('\n').filter((line) => line !== '')
        .map((line) => ({ done: line.startsWith('[x]'), text: line.slice(4) }));
}

function save(tasks: Task[]): void {
    fs.writeFileSync(FILE, tasks.map((task) => `${task.done ? '[x]' : '[ ]'} ${task.text}\n`).join(''));
}

export function main(args: string[]): void {
    let [command, ...words] = args;
    let tasks = load();
    if (command === 'add' && words.length > 0) {
        tasks.push({ done: false, text: words.join(' ') });
        save(tasks);
    } else if (command === 'list' || command === undefined) {
        tasks.forEach((task, i) => {
            let line = `${i + 1}. ${task.text}`;   // numbered from 1 for people; the array counts from 0
            console.log(task.done ? util.styleText('gray', line) : line);
        });
    } else if (command === 'done' && words.length === 1) {
        let task = tasks[Number(words[0]) - 1];
        if (task === undefined) {
            console.error(`todo: no task ${words[0]}`);
            process.exitCode = 1;
            return;
        }
        task.done = true;
        save(tasks);
    } else {
        console.error('usage: todo add <text> | todo list | todo done <n>');
        process.exitCode = 2;
    }
}
```

```lua
local fs = require('fs')
local nodeOs = require('os')
local path = require('path')
local util = require('util')

-- One task per line: "[ ] Build a furnace", or "[x] Mine some iron" once it is done.
local FILE = path.join(nodeOs.homedir(), '.todo')

local function load()
    local text, err = fs.readFile(FILE)
    if text == nil then
        if err.code == 'ENOENT' then return {} end   -- the first run: no list yet
        error(err)
    end
    local tasks = {}
    for line in text:gmatch('[^\n]+') do
        tasks[#tasks + 1] = { done = line:sub(1, 3) == '[x]', text = line:sub(5) }
    end
    return tasks
end

local function save(tasks)
    local lines = {}
    for i, task in ipairs(tasks) do
        lines[i] = (task.done and '[x] ' or '[ ] ') .. task.text .. '\n'
    end
    assert(fs.writeFile(FILE, table.concat(lines)))
end

local function main(args)
    local command = args[1]
    local tasks = load()
    if command == 'add' and #args > 1 then
        tasks[#tasks + 1] = { done = false, text = table.concat(args, ' ', 2) }
        save(tasks)
    elseif command == 'list' or command == nil then
        for i, task in ipairs(tasks) do
            local line = i .. '. ' .. task.text   -- Lua counts from 1, as the list does
            print(task.done and util.styleText('gray', line) or line)
        end
    elseif command == 'done' and #args == 2 then
        local task = tasks[tonumber(args[2])]
        if task == nil then
            process.stderr:write('todo: no task ' .. args[2] .. '\n')
            process.exitCode = 1
            return
        end
        task.done = true
        save(tasks)
    else
        process.stderr:write('usage: todo add <text> | todo list | todo done <n>\n')
        process.exitCode = 2
    end
end

return { main = main }
```

```sh
./todo.js add Mine some iron
./todo.js add Build a furnace
./todo.js done 1
./todo.js
cat ~/.todo
```

## Reading and writing
`fs.readFileSync(file, 'utf8')` reads a whole file as text, `fs.writeFileSync(file, text)` replaces it. Both work as in
Node.js and wait until they are done; [`fs`](../../api/fs) has the rest (`appendFileSync`, `readdirSync`, `mkdirSync`,
…) and forms that do not wait. In Lua they are `fs.readFile(file)` and `fs.writeFile(file, text)`, after Penlight;
Lua's own `io.open` reads and writes a file piece by piece.

`os.homedir()` is the home directory (the variable `HOME`, `/` if it is not set), and `path.join` puts a path together
without doubled slashes.

## When a file is not there
On the first run there is no list yet, and `readFileSync` fails. The error says why in its `code`: `ENOENT` means
"no such file". The program catches exactly that case and starts with an empty list; any other error (a full disk, a
directory where the file should be) it throws again, and the shell prints it. In Lua, `fs.readFile` gives nil and the
error, a table with the same `code`, as `io.open` does; `error(err)` raises it, and `assert` raises a failed write's. [Errors](../../reference/errors) lists the codes.

## Counting
The list shows numbers from 1, as people count. Arrays in JavaScript count from 0, so task `n` is `tasks[n - 1]`;
tables in Lua count from 1, so it is `tasks[n]`.

`util.styleText('gray', line)` greys out the tasks that are done: it wraps the text in the escape sequences of a colour.

## What you learnt
- [`fs.readFileSync`](../../api/fs#readFile) and [`fs.writeFileSync`](../../api/fs#writeFile) read and write files
  (`fs.readFile` and `fs.writeFile` in Lua).
- An error carries a `code` (`ENOENT`, `EACCES`, …): catch the ones you expect, let the others through.
- [`util.styleText`](../../api/util#styleText) colours text.

Next: [reminders](reminders).
