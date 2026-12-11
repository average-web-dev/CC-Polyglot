<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# process

## stdin {#stdin}

```ts
process.stdin.setEncoding('utf8');
process.stdin.on('data', (chunk) => process.stdout.write(String(chunk).toUpperCase()));
```

## stdout {#stdout}

```ts
process.stdout.write('Loading');
for (let i = 0; i < 3; i++) process.stdout.write('.');
process.stdout.write('\n');
console.log(process.stdout.isTTY ? 'on the screen' : 'into a file or a pipe');
```

## stderr {#stderr}

```ts
process.stderr.write('miner: out of fuel\n');
process.exitCode = 1;
```

## argv {#argv}

```ts
// greet Steve Alex → ['bash', '/home/greet.js', 'Steve', 'Alex']
for (const name of process.argv.slice(2)) console.log(`Hello, ${name}!`);
```

## argv0 {#argv0}

```ts
console.log(process.argv0);   // "bash"
```

## execArgv {#execArgv}

```ts
console.log(process.execArgv.length);   // 0: the shell passes no options of its own
```

## env {#env}

```ts
const home = process.env.HOME ?? '/home';
process.env.MINER_DEPTH = '32';   // seen by the programs this one starts
console.log(home);
```

## platform {#platform}

```ts
console.log(process.platform);   // "computercraft"
```

## pid {#pid}

```ts
import fs from 'fs';

fs.writeFileSync('/var/run/miner.pid', String(process.pid));
```

## ppid {#ppid}

```ts
console.log(`Started by process ${process.ppid}`);
```

## exitCode {#exitCode}

```ts
import fs from 'fs';

if (!fs.existsSync('/etc/miner.json')) {
    console.error('No configuration.');
    process.exitCode = 1;   // the program ends normally, with code 1
}
```

## cwd {#cwd}

```ts
console.log(`Working in ${process.cwd()}`);
```

## chdir {#chdir}

```ts
import fs from 'fs';

process.chdir('/home/projects');
console.log(fs.readdirSync('.'));
```

## exit {#exit}

```ts
import fs from 'fs';

if (!fs.existsSync('/disk')) {
    console.error('Insert a disk first.');
    process.exit(2);
}
```

## kill {#kill}

```ts
import fs from 'fs';

const pid = Number(fs.readFileSync('/var/run/miner.pid', 'utf8'));
process.kill(pid, 'SIGTERM');
```

## on {#on}

```ts
let saved = 0;
process.on('exit', (code) => console.log(`Saved ${saved} items, exit code ${code}`));
process.on('SIGINT', () => {
    console.log('Stopping after this item.');
    process.exit(130);
});
saved++;
```

## addListener {#addListener}

```ts
process.addListener('exit', () => console.log('Bye!'));
```

## once {#once}

```ts
process.once('SIGINT', () => console.log('Press Ctrl+C again to quit.'));
setTimeout(() => {}, 10_000);
```

## off {#off}

```ts
const confirm = () => console.log('Not now: the turtle is moving.');
process.on('SIGINT', confirm);
// … the risky part …
process.off('SIGINT', confirm);
```

## removeListener {#removeListener}

```ts
const onExit = () => console.log('Done.');
process.on('exit', onExit);
process.removeListener('exit', onExit);
```

## listenerCount {#listenerCount}

```ts
if (process.listenerCount('SIGINT') === 0) console.log('Ctrl+C ends this program.');
```

## nextTick {#nextTick}

```ts
process.nextTick(() => console.log('second'));
console.log('first');
```

## hrtime {#hrtime}

```ts
const start = process.hrtime();
for (let i = 0; i < 100_000; i++) Math.sqrt(i);
const [seconds, nanos] = process.hrtime(start);
console.log(`${seconds * 1000 + nanos / 1e6} ms`);
```

## uptime {#uptime}

```ts
console.log(`This program has run for ${process.uptime().toFixed(1)} s.`);
```

## emitWarning {#emitWarning}

```ts
process.emitWarning('The option --old is deprecated; use --new.', 'DeprecationWarning');
```
