<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 4. A real command line
The program reads its words by hand, and that shows: `todo` with a typo prints one long line of usage, `--help` does
nothing, and <kbd>Tab</kbd> knows none of its commands. This step describes the command line once, with
`defineCommand`, and lets the parser do the rest.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
`defineCommand` comes to Lua with stage L3 of the Lua runtime. Until then this page shows the TypeScript version; the
program of the [previous step](reminders) works in Lua as it is.
:::

</div>

```ts
import fs from 'fs';
import os from 'os';
import path from 'path';
import system from 'system';
import util, { defineCommand } from 'util';

export const command = defineCommand({
    name: 'todo',
    description: 'Keep a list of things to do.',
    subcommands: {
        add: defineCommand({
            description: 'Add a task',
            positionals: [{ name: 'text', required: true, variadic: true }],
        }),
        list: defineCommand({
            description: 'Show the open tasks (the default command)',
            options: { all: { short: 'a', description: 'Show the tasks that are done too' } },
        }),
        done: defineCommand({
            description: 'Tick a task off',
            positionals: [{ name: 'number', required: true, type: 'integer', min: 1 }],
        }),
        remind: defineCommand({
            description: 'Remind me in some minutes, or at an hour in the world (@18)',
            positionals: [
                { name: 'when', required: true, placeholder: 'minutes | @hour' },
                { name: 'text', required: true, variadic: true },
            ],
        }),
    },
    examples: ['todo add Mine some iron', 'todo done 1', 'todo list --all', 'todo remind 5 Check the furnace &'],
});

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

function list(tasks: Task[], all: boolean): void {
    tasks.forEach((task, i) => {
        let line = `${i + 1}. ${task.text}`;   // numbered from 1 for people; the array counts from 0
        if (!task.done) console.log(line);
        else if (all) console.log(util.styleText('gray', line));
    });
}

export function main(argv: string[]): void {
    let sub = command.parse(argv).subcommand;
    let tasks = load();
    if (sub === undefined) return list(tasks, false);
    switch (sub.name) {
        case 'list':
            return list(tasks, sub.args.get('all'));
        case 'add':
            tasks.push({ done: false, text: sub.args.positionals.text.join(' ') });
            return save(tasks);
        case 'done': {
            let task = tasks[sub.args.positionals.number - 1];
            if (task === undefined) return command.fail(`no task ${sub.args.positionals.number}`);
            task.done = true;
            return save(tasks);
        }
        case 'remind': {
            let { when, text } = sub.args.positionals;
            if (!remind(when, text.join(' '))) return command.fail(`${when}: not a number of minutes or @hour`);
            console.log('I will remind you.');
        }
    }
}
```

Try what the shell can do with the program now:

```sh
./todo.js --help
./todo.js done --help
./todo.js done two
./todo.js list -a
./todo.js d<Tab>
man ./todo.js
```

## Describing the command line
`defineCommand` takes a description of the program's command line, and `command.parse(argv)` checks the arguments
against it:

- **Subcommands** (`add`, `list`, …) are commands of their own, each with its options and positionals. The parsed
  `subcommand` says which one was given (`name`) and its arguments (`args`).
- **Options** start with `-` or `--`: `--all` or `-a`. Without a `type` an option is a flag, `true` when given.
- **Positionals** are the other words, in order. `required` ones must be there, a `variadic` one takes the rest of
  the words (an array), and `type: 'integer'` with `min: 1` turns `done 2` into the number 2 and refuses `done two`.

`--help` prints the help that the definition describes and ends the program; wrong usage prints what is wrong
(`'two' is not a number`) and ends it with exit code 2. `command.fail(message)` does the same for problems only the
program can see, such as a task that does not exist.

With TypeScript, the parsed values have the types of the definition: `sub.args.positionals.number` is a `number`,
`text` a `string[]`, and inside `case 'add':` TypeScript knows that `sub` is the `add` command.

## Tab and man
The program exports `command`. The shell reads it without running the program: <kbd>Tab</kbd> completes its
subcommands and options, and `man` shows a page made from the descriptions and `examples`. That is why the
definition is a plain object at the top level of the file, and the work starts only in `main`.

## What you learnt
- [`util.defineCommand`](../../api/util#defineCommand) describes a command line: subcommands, options, positionals.
- `parse` checks and converts the arguments; `fail` reports wrong usage.
- An exported `command` gives the program `--help`, <kbd>Tab</kbd> completion and a `man` page.

Next: [saving safely](storage).
