<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# util

## Introduction {#_intro}

```ts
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

## format {#format}

```ts
import util from 'util';

console.log(util.format('%s has %d items (%o)', 'chest', 27, { full: false }));
// "chest has 27 items ({ full: false })"
```

## formatWithOptions {#formatWithOptions}

```ts
import util from 'util';

const line = util.formatWithOptions({ colors: true, depth: 0 }, 'state: %O', { pos: { x: 1, y: 64 } });
console.log(line);
```

## inspect {#inspect}

```ts
import util from 'util';

const turtle = { fuel: 812, slots: [0, 3, 64], pos: { x: -12, y: 64, z: 30 } };
console.log(util.inspect(turtle, { depth: 0, breakLength: 40 }));
```

## inherits {#inherits}

```ts
import util from 'util';
import EventEmitter from 'events';

function Sensor(this: EventEmitter) {
    EventEmitter.call(this);
}
util.inherits(Sensor, EventEmitter);   // old style; prefer `class Sensor extends EventEmitter`
```

## promisify {#promisify}

```ts
import util from 'util';
import fs from 'fs';

const readFile = util.promisify<string>(fs.readFile);
const motd = await readFile('/rom/motd.txt', 'utf8');
console.log(motd);
```

## stripVTControlCharacters {#stripVTControlCharacters}

```ts
import util from 'util';

const coloured = util.styleText('red', 'error');
console.log(util.stripVTControlCharacters(coloured).length);   // 5
```

## styleText {#styleText}

```ts
import util from 'util';

console.log(util.styleText(['bold', 'green'], 'Done!'));
console.error(util.styleText('red', 'Out of fuel.'));
```

## isDeepStrictEqual {#isDeepStrictEqual}

```ts
import util from 'util';

const before = { x: 1, items: ['coal'] };
const after = { x: 1, items: ['coal'] };
console.log(util.isDeepStrictEqual(before, after));   // true
```

## types {#types}

```ts
import util from 'util';

const data: unknown = new Uint8Array(4);
if (util.types.isUint8Array(data)) console.log(`${data.length} bytes`);
```

## callbackify {#callbackify}

```ts
import util from 'util';

async function countItems(chest: string): Promise<number> {
    return chest.length;
}
const countWithCallback = util.callbackify(countItems);
countWithCallback('left', (err: Error | null, count: number) => console.log(err ?? count));
```

## deprecate {#deprecate}

```ts
import util from 'util';

const oldRefuel = util.deprecate(() => console.log('refuelled'), 'oldRefuel() is deprecated: use refuel()', 'DEP_MINER_1');
oldRefuel();   // prints the warning once, then refuels
```

## debuglog {#debuglog}

```ts
import util from 'util';

const debug = util.debuglog('miner');   // prints only when NODE_DEBUG=miner
debug('digging at %d', 42);
if (debug.enabled) debug('fuel: %d', 812);
```

## debug {#debug}

```ts
import util from 'util';

const log = util.debug('net');
log('sent %d bytes', 128);
```

## parseEnv {#parseEnv}

```ts
import util from 'util';
import fs from 'fs';

const settings = util.parseEnv(fs.readFileSync('/home/.env', 'utf8'));
console.log(settings.DEPTH ?? '32');
```

## aborted {#aborted}

```ts
import util from 'util';

const controller = new AbortController();
const job = {};
util.aborted(controller.signal, job).then(() => console.log('The job was cancelled.'));
setTimeout(() => controller.abort(), 1000);
```

## getSystemErrorName {#getSystemErrorName}

```ts
import util from 'util';

console.log(util.getSystemErrorName(-2));   // "ENOENT"
```

## getSystemErrorMessage {#getSystemErrorMessage}

```ts
import util from 'util';

console.log(util.getSystemErrorMessage(-2));   // "no such file or directory"
```

## getSystemErrorMap {#getSystemErrorMap}

```ts
import util from 'util';

for (const [errno, [name, message]] of util.getSystemErrorMap()) console.log(errno, name, message);
```

## toUSVString {#toUSVString}

```ts
import util from 'util';

console.log(util.toUSVString('broken \uD800 text'));   // the lone surrogate becomes U+FFFD
```

## TextEncoder {#TextEncoder}

```ts
import { TextEncoder } from 'util';

const bytes = new TextEncoder().encode('Grüße');
console.log(bytes.length);   // 7: ü and ß take two bytes each
```

## TextEncoder.encoding {#TextEncoder.encoding}

```ts
import { TextEncoder } from 'util';

console.log(new TextEncoder().encoding);   // "utf-8"
```

## TextEncoder.encode {#TextEncoder.encode}

```ts
import { TextEncoder } from 'util';
import fs from 'fs';

fs.writeFileSync('/home/hello.txt', new TextEncoder().encode('Hello!\n'));
```

## TextEncoder.encodeInto {#TextEncoder.encodeInto}

```ts
import { TextEncoder } from 'util';

const buffer = new Uint8Array(8);
const { read, written } = new TextEncoder().encodeInto('Diamonds', buffer);
console.log(read, written);   // 8 8
```

## TextDecoder {#TextDecoder}

```ts
import { TextDecoder } from 'util';

const text = new TextDecoder('utf-8', { fatal: true }).decode(new Uint8Array([0x48, 0x69]));
console.log(text);   // "Hi"
```

## TextDecoder.encoding {#TextDecoder.encoding}

```ts
import { TextDecoder } from 'util';

console.log(new TextDecoder('latin1').encoding);   // "windows-1252"
```

## TextDecoder.fatal {#TextDecoder.fatal}

```ts
import { TextDecoder } from 'util';

const decoder = new TextDecoder('utf-8', { fatal: true });
console.log(decoder.fatal);   // true: invalid bytes throw instead of becoming U+FFFD
```

## TextDecoder.ignoreBOM {#TextDecoder.ignoreBOM}

```ts
import { TextDecoder } from 'util';

console.log(new TextDecoder().ignoreBOM);   // false: a leading byte order mark is removed
```

## TextDecoder.decode {#TextDecoder.decode}

```ts
import { TextDecoder } from 'util';
import fs from 'fs';

const decoder = new TextDecoder();
console.log(decoder.decode(fs.readFileSync('/rom/motd.txt')));
```

## MIMEType {#MIMEType}

```ts
import { MIMEType } from 'util';

const type = new MIMEType('text/plain; charset=utf-8');
console.log(type.essence, type.params.get('charset'));   // "text/plain" "utf-8"
```

## MIMEType.type {#MIMEType.type}

```ts
import { MIMEType } from 'util';

console.log(new MIMEType('image/png').type);   // "image"
```

## MIMEType.subtype {#MIMEType.subtype}

```ts
import { MIMEType } from 'util';

console.log(new MIMEType('image/png').subtype);   // "png"
```

## MIMEType.essence {#MIMEType.essence}

```ts
import { MIMEType } from 'util';

const type = new MIMEType('application/json; charset=utf-8');
if (type.essence === 'application/json') console.log('JSON');
```

## MIMEType.params {#MIMEType.params}

```ts
import { MIMEType } from 'util';

const type = new MIMEType('text/html');
type.params.set('charset', 'utf-8');
console.log(String(type));   // "text/html;charset=utf-8"
```

## MIMEType.toString {#MIMEType.toString}

```ts
import { MIMEType } from 'util';

console.log(new MIMEType('TEXT/Plain').toString());   // "text/plain"
```

## MIMEType.toJSON {#MIMEType.toJSON}

```ts
import { MIMEType } from 'util';

console.log(JSON.stringify({ type: new MIMEType('text/plain') }));   // {"type":"text/plain"}
```

## MIMEParams {#MIMEParams}

```ts
import { MIMEParams } from 'util';

const params = new MIMEParams();
params.set('charset', 'utf-8');
console.log(params.toString());   // "charset=utf-8"
```

## MIMEParams.delete {#MIMEParams.delete}

```ts
import { MIMEType } from 'util';

const type = new MIMEType('text/plain; charset=latin1');
type.params.delete('charset');
console.log(type.toString());   // "text/plain"
```

## MIMEParams.get {#MIMEParams.get}

```ts
import { MIMEType } from 'util';

const charset = new MIMEType('text/plain; charset=utf-8').params.get('charset') ?? 'utf-8';
console.log(charset);
```

## MIMEParams.has {#MIMEParams.has}

```ts
import { MIMEType } from 'util';

console.log(new MIMEType('text/plain').params.has('charset'));   // false
```

## MIMEParams.set {#MIMEParams.set}

```ts
import { MIMEType } from 'util';

const type = new MIMEType('text/plain');
type.params.set('charset', 'utf-8');
```

## MIMEParams.entries {#MIMEParams.entries}

```ts
import { MIMEType } from 'util';

for (const [name, value] of new MIMEType('text/plain; charset=utf-8; format=flowed').params.entries()) {
    console.log(`${name} = ${value}`);
}
```

## MIMEParams.keys {#MIMEParams.keys}

```ts
import { MIMEType } from 'util';

console.log([...new MIMEType('text/plain; charset=utf-8').params.keys()]);   // ['charset']
```

## MIMEParams.values {#MIMEParams.values}

```ts
import { MIMEType } from 'util';

console.log([...new MIMEType('text/plain; charset=utf-8').params.values()]);   // ['utf-8']
```

## MIMEParams.toString {#MIMEParams.toString}

```ts
import { MIMEType } from 'util';

console.log(new MIMEType('text/plain; charset=utf-8').params.toString());   // "charset=utf-8"
```

## MIMEParams.toJSON {#MIMEParams.toJSON}

```ts
import { MIMEType } from 'util';

console.log(JSON.stringify(new MIMEType('text/plain; charset=utf-8').params));   // "\"charset=utf-8\""
```

## parseArgs {#parseArgs}

```ts
import { parseArgs } from 'util';

const { values, positionals } = parseArgs({
    args: process.argv.slice(2),
    options: { depth: { type: 'string', short: 'd', default: '32' }, verbose: { type: 'boolean' } },
    allowPositionals: true,
});
console.log(values.depth, values.verbose ?? false, positionals);
```

## defineCommand {#defineCommand}

```ts
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'tunnel',
    description: 'Dig a tunnel straight ahead.',
    options: { torches: { short: 't', description: 'Place a torch every 8 blocks' } },
    positionals: [{ name: 'length', required: true, type: 'integer', min: 1 }],
    examples: ['tunnel 20', 'tunnel -t 64'],
});

export function main(argv: string[]): void {
    const args = command.parse(argv);
    console.log(`Digging ${args.positionals.length} blocks${args.get('torches') ? ' with torches' : ''}.`);
}
```

## Command.definition {#Command.definition}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'ping', description: 'Ping a computer.' });
console.log(command.definition.description);   // "Ping a computer."
```

## Command.name {#Command.name}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'ping' });
console.log(command.name);   // "ping"
```

## Command.description {#Command.description}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'ping', description: 'Ping a computer.' });
console.log(command.description ?? '');
```

## Command.parse {#Command.parse}

```ts
import { defineCommand } from 'util';

const command = defineCommand({
    name: 'refuel',
    options: { all: { short: 'a', description: 'Use every fuel item' } },
});
// --help prints the help and exits with 0; a wrong option prints the error and exits with 2.
const args = command.parse(process.argv.slice(2));
console.log(args.get('all') ? 'all of it' : 'one item');
```

## Command.tryParse {#Command.tryParse}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', positionals: [{ name: 'steps', type: 'integer' }] });
const outcome = command.tryParse(['ten']);
if (outcome.ok) console.log(outcome.args.positionals.steps);
else if ('error' in outcome) console.log(outcome.error.message);   // the usage error, without exiting
```

## Command.fail {#Command.fail}

```ts
import { defineCommand } from 'util';
import fs from 'fs';

export const command = defineCommand({ name: 'show', positionals: [{ name: 'file', required: true }] });

export function main(argv: string[]): void {
    const args = command.parse(argv);
    if (!fs.existsSync(args.positionals.file)) command.fail(`no such file: ${args.positionals.file}`);   // exit 2
    console.log(fs.readFileSync(args.positionals.file, 'utf8'));
}
```

## Command.usage {#Command.usage}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', positionals: [{ name: 'steps', type: 'integer' }] });
console.log(command.usage());   // "Usage: go [steps]"
```

## Command.help {#Command.help}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', description: 'Move the turtle.' });
console.log(command.help(undefined, 40));   // the --help text, wrapped at 40 columns
```

## Command.complete {#Command.complete}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'paint', options: { color: { choices: ['red', 'green', 'blue'] } } });
console.log(command.complete(['--color'], 'g'));   // ['green']
```

## Args.has {#Args.has}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', options: { steps: { type: 'integer' } } });
const args = command.parse(['--steps', '3']);
if (args.has('steps')) console.log('steps given');
```

## Args.get {#Args.get}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', options: { steps: { type: 'integer', default: 1 } } });
const steps: number = command.parse([]).get('steps');   // 1, typed from the definition
console.log(steps);
```

## Args.values {#Args.values}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'go', options: { up: {}, steps: { type: 'integer' } } });
console.log(command.parse(['--up', '--steps', '2']).values);   // { up: true, steps: 2 }
```

## Args.positionals {#Args.positionals}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'cp', positionals: [{ name: 'from', required: true }, { name: 'to', required: true }] });
const { from, to } = command.parse(['a.txt', 'b.txt']).positionals;
console.log(from, to);
```

## Args.rest {#Args.rest}

```ts
import { defineCommand } from 'util';

const command = defineCommand({ name: 'copy', positionals: [{ name: 'from', required: true }, { name: 'to', variadic: true }] });
console.log(command.parse(['a.txt', 'b.txt', 'c.txt']).rest);   // ['a.txt', 'b.txt', 'c.txt']
```

## Args.subcommand {#Args.subcommand}

```ts
import { defineCommand } from 'util';

const command = defineCommand({
    name: 'todo',
    subcommands: {
        add: defineCommand({ name: 'add', positionals: [{ name: 'text', required: true }] }),
        list: defineCommand({ name: 'list' }),
    },
});
const args = command.parse(['add', 'buy coal']);
if (args.subcommand?.name === 'add') console.log(args.subcommand.args.positionals.text);
```
