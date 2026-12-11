<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 5. Saving safely
`writeFileSync` replaces the file's contents. If the computer stops halfway through (the chunk is unloaded, the server
shuts down), the file may be cut off, and the list is gone. And if two `todo add` run at once, both read the old list,
and the one that writes last wins: the other task is lost. The `storage` module solves both, and makes the program
shorter.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
`storage` comes to Lua with stage L5 of the Lua runtime. Until then this page shows the TypeScript version.
:::

</div>

```ts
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
    if (sub === undefined) return list(tasks.get() ?? [], false);
    switch (sub.name) {
        case 'list':
            return list(tasks.get() ?? [], sub.args.get('all'));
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

The list starts empty, as it now lives in another file: `/var/lib/todo.json`. Remove the old one with `rm ~/.todo`.

## A stored value
`storage.open<Task[]>('todo')` names a value kept in `/var/lib/todo.json` as JSON, so the tasks are objects again and
need no text format of their own:

- `get()` returns the value, or `undefined` while there is none.
- `set(value)` replaces it **atomically**: it writes a new file next to the old one and then renames it. A crash leaves
  the old list or the new one, never half of one.
- `update(fn)` reads, changes and writes the value **under a lock**. A second program that wants to update it waits
  until the first is done, so two `todo add` at once both get in. `fn` gets the current value (or `undefined`) and
  returns the new one.

## Locks
The lock is a file, `/var/lib/.todo.lock`, that names the process holding it. A lock whose process has ended counts as
free, so a program that crashes does not block the list for ever. `storage.lock(name, fn)` takes the same lock for
work of your own, for example to read the list, ask the player something and only then write it.

## What you learnt
- [`storage.open`](../../api/storage#open) keeps a value that survives a crash mid-write.
- [`update`](../../api/storage#StoredValue.update) changes it safely when several programs use it at once.
- Program state belongs in `/var/lib`, settings in `/etc` (the next step).

Next: [settings](config).
