<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# util

## Introduction {#_intro}

<!-- seed -->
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
