<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# child_process

## spawn {#spawn}

```ts
import { spawn, spawnSync } from 'child_process';

const job = spawn('stripmine', ['32'], { stdio: 'inherit' });
job.on('exit', (code) => console.log(`stripmine ended: ${code}`));

const { stdout } = spawnSync('ls', ['/home']);   // the sync flavour waits and collects
console.log(stdout);
```

## exec {#exec}

```ts
import { exec, execSync } from 'child_process';

exec('ls /rom | wc -l', (error, stdout) => {
    if (!error) console.log(`${stdout.trim()} entries in /rom`);
});
console.log(execSync('date'));
```

## run {#run}

```ts
import { run } from 'child_process';

const code = run('edit', ['/home/notes.txt']);   // takes the terminal until the editor quits
console.log(`edit exited with ${code}`);
```

## PipeReadable.fd {#PipeReadable.fd}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
console.log(child.stdout?.fd);
```

## PipeReadable.isTTY {#PipeReadable.isTTY}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
console.log(child.stdout?.isTTY);   // false: a pipe, not a terminal
```

## PipeReadable.readable {#PipeReadable.readable}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
if (child.stdout?.readable) child.stdout.on('data', (text) => console.log(text));
```

## PipeReadable.readableFlowing {#PipeReadable.readableFlowing}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
console.log(child.stdout?.readableFlowing);   // null: nobody reads yet
child.stdout?.on('data', () => {});
console.log(child.stdout?.readableFlowing);   // true
```

## PipeReadable.readableEnded {#PipeReadable.readableEnded}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.on('close', () => console.log(child.stdout?.readableEnded));   // true
```

## PipeReadable.pause {#PipeReadable.pause}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', (text) => {
    console.log(text);
    child.stdout?.pause();
    setTimeout(() => child.stdout?.resume(), 500);   // slow down
});
```

## PipeReadable.resume {#PipeReadable.resume}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.resume();   // read and drop the output
```

## PipeReadable.isPaused {#PipeReadable.isPaused}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.pause();
console.log(child.stdout?.isPaused());   // true
```

## PipeReadable.setEncoding {#PipeReadable.setEncoding}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.setEncoding('utf8');   // chunks are strings already; for Node code that sets it
```

## PipeReadable.ref {#PipeReadable.ref}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.unref();
child.stdout?.ref();   // keeps the program running while the pipe is open again
```

## PipeReadable.unref {#PipeReadable.unref}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', (text) => console.log(text));
child.stdout?.unref();   // do not wait for the output to end
```

## PipeReadable.readSync {#PipeReadable.readSync}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
let chunk: string | undefined;
while ((chunk = child.stdout?.readSync()) !== undefined) console.log(chunk);
```

## PipeReadable.destroy {#PipeReadable.destroy}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.destroy();   // not interested in the output
```

## PipeReadable.on {#PipeReadable.on}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
let text = '';
child.stdout?.on('data', (chunk) => (text += chunk));
child.stdout?.on('end', () => console.log(text.split('\n').length, 'lines'));
```

## PipeReadable.once {#PipeReadable.once}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.once('data', (first: string) => console.log(`first chunk: ${first}`));
```

## PipeReadable.off {#PipeReadable.off}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
const show = (text: string) => console.log(text);
child.stdout?.on('data', show);
child.stdout?.off('data', show);
```

## PipeReadable.removeListener {#PipeReadable.removeListener}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
const show = (text: string) => console.log(text);
child.stdout?.on('data', show);
child.stdout?.removeListener('data', show);
```

## PipeReadable.removeAllListeners {#PipeReadable.removeAllListeners}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', (text) => console.log(text));
child.stdout?.removeAllListeners('data');
```

## PipeReadable.emit {#PipeReadable.emit}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', (text) => console.log(text));
child.stdout?.emit('data', '(a line we made up)\n');
```

## PipeReadable.listenerCount {#PipeReadable.listenerCount}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', () => {});
console.log(child.stdout?.listenerCount('data'));   // 1
```

## PipeReadable.setRawMode {#PipeReadable.setRawMode}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
// A pipe has no raw mode: only a TTY stream has setRawMode.
console.log(child.stdout?.setRawMode === undefined);   // true
```

## PipeReadable.isRaw {#PipeReadable.isRaw}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
console.log(child.stdout?.isRaw);   // undefined: only a TTY stream has a raw mode
```

## ChildProcess.pid {#ChildProcess.pid}

```ts
import { spawn } from 'child_process';

const child = spawn('gps', ['host', '0', '64', '0']);
console.log(`gps host runs as pid ${child.pid}`);
```

## ChildProcess.tty {#ChildProcess.tty}

```ts
import { spawn } from 'child_process';

const child = spawn('worm', [], { stdio: 'inherit' });
console.log(child.tty !== null);   // it shares this program's terminal
```

## ChildProcess.stdin {#ChildProcess.stdin}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.write('pear\napple\n');
child.stdin?.end();
child.stdout?.on('data', (text) => console.log(text));
```

## ChildProcess.stdout {#ChildProcess.stdout}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.stdout?.on('data', (text) => console.log(text.toUpperCase()));
```

## ChildProcess.stderr {#ChildProcess.stderr}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['/missing'], { stdio: 'pipe' });
child.stderr?.on('data', (text) => console.error(`ls complained: ${text}`));
```

## ChildProcess.exitCode {#ChildProcess.exitCode}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.on('exit', () => console.log(child.exitCode));
```

## ChildProcess.signalCode {#ChildProcess.signalCode}

```ts
import { spawn } from 'child_process';

const child = spawn('sleep', ['60']);
child.on('exit', () => console.log(child.signalCode));   // SIGTERM
child.kill();
```

## ChildProcess.killed {#ChildProcess.killed}

```ts
import { spawn } from 'child_process';

const child = spawn('sleep', ['60']);
child.kill('SIGINT');
console.log(child.killed);   // true: the signal was sent
```

## ChildProcess.kill {#ChildProcess.kill}

```ts
import { spawn } from 'child_process';

const child = spawn('stripmine', ['64']);
setTimeout(() => child.kill('SIGINT'), 60_000);   // as Ctrl+C after a minute
```

## ChildProcess.on {#ChildProcess.on}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.on('exit', (code, signal) => console.log(code ?? signal));
child.on('error', (error: Error) => console.error(error.message));
```

## ChildProcess.once {#ChildProcess.once}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.once('close', () => console.log('all output read'));
```

## ChildProcess.off {#ChildProcess.off}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
const done = () => console.log('done');
child.on('exit', done);
child.off('exit', done);
```

## ChildProcess.emit {#ChildProcess.emit}

```ts
import { spawn } from 'child_process';

const child = spawn('ls', ['-l', '/rom'], { stdio: 'pipe' });
child.on('exit', (code) => console.log(`exit ${code}`));
child.emit('exit', 0, null);   // calls the listeners now
```

## PipeWritable.fd {#PipeWritable.fd}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.fd);
```

## PipeWritable.isTTY {#PipeWritable.isTTY}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.isTTY);   // false
```

## PipeWritable.writable {#PipeWritable.writable}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
if (child.stdin?.writable) child.stdin.write('b\na\n');
```

## PipeWritable.writableEnded {#PipeWritable.writableEnded}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.end();
console.log(child.stdin?.writableEnded);   // true
```

## PipeWritable.end {#PipeWritable.end}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.end('cherry\nbanana\n', () => console.log('all written'));
```

## PipeWritable.destroy {#PipeWritable.destroy}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.destroy();   // sort sees the end of its input
```

## PipeWritable.on {#PipeWritable.on}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
const lines = Array.from({ length: 1000 }, (_, i) => `${i}\n`);
const next = (): void => {
    while (lines.length > 0) if (!child.stdin?.write(lines.shift()!)) return;   // full: wait for 'drain'
    child.stdin?.end();
};
child.stdin?.on('drain', next);
next();
```

## PipeWritable.once {#PipeWritable.once}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.once('finish', () => console.log('sort has all its input'));
child.stdin?.end('b\na\n');
```

## PipeWritable.off {#PipeWritable.off}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
const report = () => console.log('drained');
child.stdin?.on('drain', report);
child.stdin?.off('drain', report);
```

## PipeWritable.removeListener {#PipeWritable.removeListener}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
const report = () => console.log('drained');
child.stdin?.on('drain', report);
child.stdin?.removeListener('drain', report);
```

## PipeWritable.removeAllListeners {#PipeWritable.removeAllListeners}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.removeAllListeners();
```

## PipeWritable.emit {#PipeWritable.emit}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.on('finish', () => console.log('finished'));
child.stdin?.emit('finish');
```

## PipeWritable.listenerCount {#PipeWritable.listenerCount}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.listenerCount('drain'));
```

## PipeWritable.write {#PipeWritable.write}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
child.stdin?.write('zebra\n');
child.stdin?.write('aardvark\n', () => child.stdin?.end());
```

## PipeWritable.columns {#PipeWritable.columns}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.columns);   // undefined: a pipe has no size
```

## PipeWritable.rows {#PipeWritable.rows}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.rows ?? 'no rows: not a terminal');
```

## PipeWritable.hasColors {#PipeWritable.hasColors}

```ts
import { spawn } from 'child_process';

const child = spawn('sort', [], { stdio: 'pipe' });
console.log(child.stdin?.hasColors?.() ?? false);   // false: a pipe has no colours
```

