<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 3. Reminders
So far the program does its work and ends at once. A reminder has to wait: `todo remind 5 Check the furnace` reminds
you in five minutes, `todo remind @18 Go home` at 18:00 in the world. This step is about waiting, and about how a
program knows that it is finished.

```ts
import fs from 'fs';
import os from 'os';
import path from 'path';
import system from 'system';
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

// "5": in five minutes; "@18": at 18:00 in the world. Returns false if `when` is neither.
function remind(when: string, text: string): boolean {
    let message = util.styleText('yellow', `Reminder: ${text}`);
    if (when.startsWith('@')) {
        let hour = Number(when.slice(1));
        if (!(hour >= 0 && hour < 24)) return false;
        let alarm = system.setAlarm(hour);
        // A listener alone does not keep a program running; this timer does, until the alarm comes.
        setInterval(() => {}, 60_000);
        system.on('alarm', (id) => {
            if (id !== alarm) return;
            console.log(message);
            process.exit();
        });
    } else {
        let minutes = Number(when);
        if (!(minutes > 0)) return false;
        // Once the timer has fired, nothing is left to wait for, and the program ends.
        setTimeout(() => console.log(message), minutes * 60_000);
    }
    return true;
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
    } else if (command === 'remind' && words.length > 1 && remind(words[0], words.slice(1).join(' '))) {
        console.log('I will remind you.');
    } else {
        console.error('usage: todo add <text> | todo list | todo done <n> | todo remind <minutes | @hour> <text>');
        process.exitCode = 2;
    }
}
```

```lua
local fs = require('fs')
local nodeOs = require('os')
local path = require('path')
local system = require('system')
local util = require('util')
local timer = require('timer')

-- One task per line: "[ ] Build a furnace", or "[x] Mine some iron" once it is done.
local FILE = path.join(nodeOs.homedir(), '.todo')

local function load()
    local ok, text = pcall(fs.readFileSync, FILE, 'utf8')
    if not ok then
        if text.code == 'ENOENT' then return {} end   -- the first run: no list yet
        error(text)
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
    fs.writeFileSync(FILE, table.concat(lines))
end

-- "5": in five minutes; "@18": at 18:00 in the world. Returns false if `when` is neither.
local function remind(when, text)
    local message = util.styleText('yellow', 'Reminder: ' .. text)
    if when:sub(1, 1) == '@' then
        local hour = tonumber(when:sub(2))
        if hour == nil or hour < 0 or hour >= 24 then return false end
        local alarm = system.setAlarm(hour)
        -- A listener alone does not keep a program running; this timer does, until the alarm comes.
        timer.every(60000, function() end)
        system.on('alarm', function(id)
            if id ~= alarm then return end
            print(message)
            process.exit()
        end)
    else
        local minutes = tonumber(when)
        if minutes == nil or minutes <= 0 then return false end
        -- Once the timer has fired, nothing is left to wait for, and the program ends.
        timer.after(minutes * 60000, function() print(message) end)
    end
    return true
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
    elseif command == 'remind' and #args > 2 and remind(args[2], table.concat(args, ' ', 3)) then
        print('I will remind you.')
    else
        process.stderr:write('usage: todo add <text> | todo list | todo done <n> | todo remind <minutes | @hour> <text>\n')
        process.exitCode = 2
    end
end

return { main = main }
```

```sh
./todo.js remind 1 Check the furnace &
./todo.js remind @18 Go home &
```

## Waiting without blocking
`setTimeout(fn, ms)` calls `fn` once the time has passed, as in a browser or Node.js; `main` does not wait for it, it
returns at once. The program keeps running in the background, though, because it still has something to wait for:
the timer. Once the timer has fired and printed the reminder, nothing is left, and the program ends by itself.

The `&` at the end of the command line runs the program as a background job, so the shell is free while it waits.
`jobs` lists the jobs, `fg` brings one to the front, where <kbd>Ctrl</kbd>+<kbd>C</kbd> ends it.

## Time in the world
`system.setAlarm(18)` sets an alarm for 18:00 in the world: in-game hours, from 0 to 24. When the time comes, the
computer sends the event `alarm` with the alarm's id; `system.on('alarm', …)` listens for it. Days in Minecraft are 20
minutes long, so the alarm comes after at most that long.

Listening alone does not keep a program alive (it could wait for ever), so the program also starts a timer that does
nothing but keep it running. When the alarm comes, `process.exit()` ends the program at once, timer or no timer.

## When a program ends
A program ends when:
- it has nothing left to wait for: no timers, no reading from the keyboard, no operation under way; or
- it calls `process.exit(code)`, from anywhere; or
- an error is not caught, or someone presses <kbd>Ctrl</kbd>+<kbd>C</kbd> (exit code 1 or 130).

The computer then removes its timers and listeners; nothing of it stays behind.

## What you learnt
- [`setTimeout`](../../api/timers#setTimeout) and [`setInterval`](../../api/timers#setInterval) run code later, without
  blocking.
- [`system.setAlarm`](../../api/system#setAlarm) and the [`alarm`](../../api/events-native#alarm) event follow the
  time in the world.
- A program runs while it has something to wait for; [`process.exit`](../../api/process#exit) ends it at once.

Next: [a real command line](command-line).
