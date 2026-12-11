<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# readline

## Interface {#Interface}

```ts
import { Interface } from 'readline/promises';

const rl = new Interface({ input: process.stdin, output: process.stdout });
const name = await rl.question('Your name? ');
console.log(`Hello, ${name}!`);
rl.close();
```

## Interface.question {#Interface.question}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.question('Depth? ', (answer) => {
    console.log(`digging ${Number(answer)} blocks`);
    rl.close();
});
```

## Interface.input {#Interface.input}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.input === process.stdin);   // true
```

## Interface.output {#Interface.output}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.output?.write('written through the interface\n');
```

## Interface.terminal {#Interface.terminal}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.terminal ? 'line editing and history' : 'plain lines (a pipe)');
```

## Interface.line {#Interface.line}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('SIGINT', () => {
    if (rl.line === '') rl.close();   // Ctrl+C on an empty line quits
    else console.log(`\n(not sent: ${rl.line})`);
});
```

## Interface.cursor {#Interface.cursor}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
process.stdin.on('keydown', () => console.error(`cursor at ${rl.cursor}`));
```

## Interface.history {#Interface.history}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('close', () => console.log(`${rl.history.length} lines typed`));
```

## Interface.historySize {#Interface.historySize}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout, historySize: 50 });
console.log(rl.historySize);   // 50
```

## Interface.historyIndex {#Interface.historyIndex}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', () => console.log(rl.historyIndex));   // -1: not browsing the history
```

## Interface.removeHistoryDuplicates {#Interface.removeHistoryDuplicates}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, removeHistoryDuplicates: true });
console.log(rl.removeHistoryDuplicates);
```

## Interface.crlfDelay {#Interface.crlfDelay}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.crlfDelay);   // ms within which \r\n counts as one line end
```

## Interface.tabSize {#Interface.tabSize}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout, tabSize: 4 });
console.log(rl.tabSize);
```

## Interface.completer {#Interface.completer}

```ts
import readline from 'readline';

const commands = ['dig', 'drop', 'refuel', 'quit'];
const rl = readline.createInterface({
    input: process.stdin,
    output: process.stdout,
    completer: (line: string): [string[], string] => [commands.filter((c) => c.startsWith(line)), line],
});
console.log(rl.completer !== undefined);
```

## Interface.isCompletionEnabled {#Interface.isCompletionEnabled}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.isCompletionEnabled);   // false without a completer
```

## Interface.closed {#Interface.closed}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.close();
console.log(rl.closed);   // true
```

## Interface.paused {#Interface.paused}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.pause();
console.log(rl.paused);   // true
```

## Interface.columns {#Interface.columns}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(`lines wrap after ${rl.columns} columns`);
```

## Interface.setPrompt {#Interface.setPrompt}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.setPrompt('turtle> ');
rl.prompt();
rl.on('line', (line) => {
    console.log(`running ${line}`);
    rl.prompt();
});
```

## Interface.getPrompt {#Interface.getPrompt}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.setPrompt('> ');
console.log(JSON.stringify(rl.getPrompt()));
```

## Interface.prompt {#Interface.prompt}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.prompt();   // shows '> ' and waits for a line
rl.on('line', (line) => {
    if (line === 'exit') rl.close();
    else rl.prompt();
});
```

## Interface.pause {#Interface.pause}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line) => {
    rl.pause();   // no more lines until this one is handled
    setTimeout(() => {
        console.log(`done: ${line}`);
        rl.resume();
    }, 1000);
});
```

## Interface.resume {#Interface.resume}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.pause();
setTimeout(() => rl.resume(), 2000);
```

## Interface.write {#Interface.write}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.write('default answer');   // as if typed: the user can edit it
rl.on('line', (line) => console.log(line));
```

## Interface.getCursorPos {#Interface.getCursorPos}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.write('some text');
const { rows, cols } = rl.getCursorPos();   // relative to the prompt
console.log(rows, cols);
```

## Interface.clearLine {#Interface.clearLine}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.write('oops');
rl.clearLine();
```

## Interface.close {#Interface.close}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line) => {
    if (line === 'quit') rl.close();
});
rl.on('close', () => console.log('bye'));
```

## Interface.on {#Interface.on}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line) => console.log(`you typed ${line}`));
rl.on('SIGINT', () => rl.close());
rl.on('close', () => process.exit(0));
```

## Interface.addListener {#Interface.addListener}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.addListener('line', (line: string) => console.log(line));
```

## Interface.prependListener {#Interface.prependListener}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line: string) => console.log('second', line));
rl.prependListener('line', (line: string) => console.log('first', line));
```

## Interface.once {#Interface.once}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.once('line', (first: string) => console.log(`first answer: ${first}`));
```

## Interface.prependOnceListener {#Interface.prependOnceListener}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line: string) => console.log(line));
rl.prependOnceListener('line', () => console.log('(the first line)'));
```

## Interface.off {#Interface.off}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
const echo = (line: string) => console.log(line);
rl.on('line', echo);
rl.off('line', echo);
```

## Interface.removeListener {#Interface.removeListener}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
const echo = (line: string) => console.log(line);
rl.on('line', echo);
rl.removeListener('line', echo);
```

## Interface.removeAllListeners {#Interface.removeAllListeners}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.removeAllListeners('line');
```

## Interface.emit {#Interface.emit}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', (line) => console.log(`got ${line}`));
rl.emit('line', 'help');   // as if the user typed it
```

## Interface.listenerCount {#Interface.listenerCount}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.listenerCount('line'));
```

## Interface.listeners {#Interface.listeners}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', console.log);
console.log(rl.listeners('line').length);   // 1
```

## Interface.eventNames {#Interface.eventNames}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.on('line', () => {});
console.log(rl.eventNames());
```

## Interface.setMaxListeners {#Interface.setMaxListeners}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
rl.setMaxListeners(20);   // no leak warning below 20 listeners per event
```

## Interface.getMaxListeners {#Interface.getMaxListeners}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
console.log(rl.getMaxListeners());   // 10
```

## createInterface {#createInterface}

```ts
import readline from 'readline';

const rl = readline.createInterface({ input: process.stdin, output: process.stdout, prompt: '> ' });
rl.prompt();
rl.on('line', (line) => {
    console.log(line.split('').reverse().join(''));
    rl.prompt();
});
```

## cursorTo {#cursorTo}

```ts
import readline from 'readline';

readline.cursorTo(process.stdout, 0, 0);   // top left (from 0)
process.stdout.write('Status: OK');
```

## moveCursor {#moveCursor}

```ts
import readline from 'readline';

process.stdout.write('Loading…');
readline.moveCursor(process.stdout, -8, 0);   // back to the start of the word
process.stdout.write('Done!   ');
```

## clearLine {#clearLine}

```ts
import readline from 'readline';

let percent = 0;
const timer = setInterval(() => {
    readline.clearLine(process.stdout, 0);   // 0: the whole line
    readline.cursorTo(process.stdout, 0);
    process.stdout.write(`${(percent += 10)} %`);
    if (percent >= 100) clearInterval(timer);
}, 200);
```

## clearScreenDown {#clearScreenDown}

```ts
import readline from 'readline';

readline.cursorTo(process.stdout, 0, 2);
readline.clearScreenDown(process.stdout);   // keep the first two lines
```

## promises {#promises}

```ts
import readline from 'readline';

const rl = readline.promises.createInterface({ input: process.stdin, output: process.stdout });
const answer = await rl.question('Continue? (y/n) ');
rl.close();
if (answer !== 'y') process.exit(1);
```

