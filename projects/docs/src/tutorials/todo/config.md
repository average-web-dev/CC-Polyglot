<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 6. Settings
Some players want to see the tasks that are done every time, others want their reminders in green. Instead of more
options on every call, the program gets settings that stay: `config` keeps them in `/etc/todo.json`, checks them, and
the `config` program changes them.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
`config` comes to Lua with stage L5 of the Lua runtime. Until then this page shows the TypeScript version.
:::

</div>

```ts
import config from 'config';
import storage from 'storage';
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

interface Task {
    done: boolean;
    text: string;
}

// The list, kept in /var/lib/todo.json.
const tasks = storage.open<Task[]>('todo');

const COLORS = ['yellow', 'green', 'cyan', 'magenta', 'red'] as const;

// The settings, kept in /etc/todo.json and changed with `config set todo.<key> <value>`.
const settings = config.define('todo', {
    showDone: { type: 'boolean', default: false, description: 'Show the tasks that are done without --all' },
    color: { type: 'string', enum: COLORS, default: 'yellow', description: 'The colour of reminders' },
});

// "5": in five minutes; "@18": at 18:00 in the world. Returns false if `when` is neither.
function remind(when: string, text: string): boolean {
    let color = settings.get('color') as (typeof COLORS)[number];
    let message = util.styleText(color, `Reminder: ${text}`);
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
    if (sub === undefined) return list(tasks.get() ?? [], settings.get('showDone'));
    switch (sub.name) {
        case 'list':
            return list(tasks.get() ?? [], sub.args.get('all') || settings.get('showDone'));
        case 'add': {
            let text = sub.args.positionals.text.join(' ');
            // update() reads, changes and writes under a lock: two todo add at once both get in.
            tasks.update((old = []) => [...old, { done: false, text }]);
            return;
        }
        case 'done': {
            let number = sub.args.positionals.number;
            let found = false;
            tasks.update((old = []) => {
                found = number <= old.length;
                if (found) old[number - 1].done = true;
                return old;
            });
            if (!found) return command.fail(`no task ${number}`);
            return;
        }
        case 'remind': {
            let { when, text } = sub.args.positionals;
            if (!remind(when, text.join(' '))) return command.fail(`${when}: not a number of minutes or @hour`);
            console.log('I will remind you.');
        }
    }
}
```

Change the settings from the shell:

```sh
config set todo.showDone true
config set todo.color green
config list todo.
config unset todo.color
```

## Defining settings
`config.define('todo', schema)` names the settings and describes each key: its `type`, its `default`, a
`description`, and what is allowed (`enum`, `min`, `max`, …). `settings.get('showDone')` returns the stored value, or
the default while there is none or the stored one does not fit the schema, so the program never sees a wrong type.
With TypeScript, `get` knows the type from the schema: `showDone` is a `boolean`. `settings.set(key, value)` checks a
value before it stores it.

The `config` program is a process of its own and does not know `todo`'s schema, as every program defines its own when
it runs. It stores what you give it and says so (`not defined in this boot, stored without validation`); `true` and
numbers are read as JSON, anything else as text. The check happens when `todo` reads the value:
`config set todo.color pink` changes nothing, the reminders stay yellow. `config unset` goes back to the default.

## Settings that change
`get` reads the file every time, so the next `todo` sees a change at once. A program that runs for a long time, such
as a service, can listen for changes with `settings.on('change', …)` and react to them.

## What you learnt
- [`config.define`](../../api/config#define) describes settings, with types, defaults and checks.
- The [`config` program](../../programs/config) lists and changes them; `/etc` holds the files.
- State goes into `storage` (`/var/lib`), settings into `config` (`/etc`).

That is the whole program. From here, try adding a `todo remove <n>`, due dates, or a list per project.
