<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# tty

## TTY {#TTY}

```ts
import { spawn } from 'child_process';
import { TTY } from 'tty';

const tty = new TTY(51, 19);
const child = spawn('ls', ['-l', '/rom'], { stdio: tty });
child.on('exit', () => console.log(tty.readOutput()));   // what ls showed on it
```

## TTY.from {#TTY.from}

```ts
import { TTY } from 'tty';
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
const tty = TTY.from(monitor.getTty());   // the monitor's terminal, with its streams
tty.stdout.write('Hello, monitor\n');
```

## TTY.stdin {#TTY.stdin}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stdin.on('data', (text) => console.log(`a program would read: ${text}`));
tty.input('hello\n');
```

## TTY.stdout {#TTY.stdout}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stdout.write('drawn on the virtual TTY\n');
console.log(tty.readOutput());
```

## TTY.stderr {#TTY.stderr}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stderr.write('an error\n');
console.log(tty.readErrorOutput());
```

## TTY.handle {#TTY.handle}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
console.log(`virtual TTY ${tty.handle.getId()}`);
```

## TTY.columns {#TTY.columns}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
console.log(tty.columns, tty.rows);   // 51 19
```

## TTY.rows {#TTY.rows}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.setSize(80, 25);
console.log(tty.rows);   // 25
```

## TTY.isRaw {#TTY.isRaw}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
console.log(tty.isRaw);   // false: cooked, with line editing
```

## TTY.setRawMode {#TTY.setRawMode}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.setRawMode(true);   // keys reach the program as typed
```

## TTY.isColor {#TTY.isColor}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
console.log(tty.isColor());   // true: a virtual TTY takes colours
```

## TTY.setSize {#TTY.setSize}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.setSize(26, 20);   // as small as a pocket computer
```

## TTY.readOutput {#TTY.readOutput}

```ts
import { spawn } from 'child_process';
import { TTY } from 'tty';

const tty = new TTY(51, 19);
spawn('ls', ['/rom'], { stdio: tty });
let text = '';
for (let chunk = tty.readOutput(); chunk !== undefined; chunk = tty.readOutput()) text += chunk;
console.log(text);
```

## TTY.readErrorOutput {#TTY.readErrorOutput}

```ts
import { spawn } from 'child_process';
import { TTY } from 'tty';

const tty = new TTY(51, 19);
spawn('ls', ['/nope'], { stdio: tty }).on('exit', () => console.log(tty.readErrorOutput()));
```

## TTY.input {#TTY.input}

```ts
import { spawn } from 'child_process';
import { TTY } from 'tty';

const tty = new TTY(51, 19);
spawn('sort', [], { stdio: tty });
tty.input('pear\napple\n');   // as if typed on it
```

## TTY.cursorColumn {#TTY.cursorColumn}

```ts
import { TTY } from 'tty';
import screen from 'screen';

const tty = TTY.from(screen.getConsole(0));
console.log(tty.cursorColumn());   // where the next character goes on the screen
```

## TTY.hasFramebuffer {#TTY.hasFramebuffer}

```ts
import { TTY } from 'tty';
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
console.log(TTY.from(monitor.getTty()).hasFramebuffer());   // true for monitors
```

## TTY.openFramebuffer {#TTY.openFramebuffer}

```ts
import { TTY } from 'tty';
import peripheral from 'peripheral';

const [monitor] = peripheral.find('monitor');
const fb = TTY.from(monitor.getTty()).openFramebuffer();
fb.clear(4);   // the whole monitor in colour 4
```

## ReadStream {#ReadStream}

```ts
import { ReadStream } from 'tty';
import screen from 'screen';

const keys = new ReadStream(screen.getConsole(1));   // read what is typed on console 1
keys.on('data', (text) => console.log(`console 1: ${text}`));
```

## ReadStream.setFlowing {#ReadStream.setFlowing}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stdin.setFlowing(null);   // as fresh: nobody reads yet
```

## ReadStream.discard {#ReadStream.discard}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.input('typed too early\n');
tty.stdin.discard();   // drop it
```

## ReadStream.readSync {#ReadStream.readSync}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.input('42\n');
console.log(tty.stdin.readSync());   // 42 and the newline
```

## ReadStream.readRawSync {#ReadStream.readRawSync}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.setRawMode(true);
tty.input('\x1b[A');   // the up arrow
console.log(JSON.stringify(tty.stdin.readRawSync()));
```

## ReadStream.setKeyboardProtocol {#ReadStream.setKeyboardProtocol}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.setRawMode(true);
tty.stdin.setKeyboardProtocol('legacy');   // presses only, no releases
```

## ReadStream.getKeyboardProtocol {#ReadStream.getKeyboardProtocol}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
console.log(tty.stdin.getKeyboardProtocol());   // kitty
```

## ReadStream.removeListenersOf {#ReadStream.removeListenersOf}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stdin.on('data', () => {});
tty.stdin.removeListenersOf(process.pid);   // drop what this process added
```

## ReadStream.fd {#ReadStream.fd}

```ts
console.log(process.stdin.fd);   // 0
```

## ReadStream.isTTY {#ReadStream.isTTY}

```ts
if (!process.stdin.isTTY) console.error('reading from a pipe: no keys or mouse');
```

## ReadStream.readable {#ReadStream.readable}

```ts
console.log(process.stdin.readable);
```

## ReadStream.isRaw {#ReadStream.isRaw}

```ts
process.stdin.setRawMode(true);
console.log(process.stdin.isRaw);   // true
```

## ReadStream.isMousePixels {#ReadStream.isMousePixels}

```ts
import { CSI } from 'tty';

process.stdout.write(CSI.mouse(true, { pixels: true }));
console.log(process.stdin.isMousePixels());   // true: mouse reports in pixels
```

## ReadStream.readableFlowing {#ReadStream.readableFlowing}

```ts
console.log(process.stdin.readableFlowing);   // null until someone reads
process.stdin.on('data', () => {});
console.log(process.stdin.readableFlowing);   // true
```

## ReadStream.setRawMode {#ReadStream.setRawMode}

```ts
process.stdin.setRawMode(true);
process.stdin.on('keydown', (event) => console.log(event.code));
```

## ReadStream.pause {#ReadStream.pause}

```ts
process.stdin.on('data', (line) => {
    console.log(line);
    process.stdin.pause();   // the program may end now
});
```

## ReadStream.resume {#ReadStream.resume}

```ts
process.stdin.resume();   // keeps the program running, reading and dropping input
```

## ReadStream.isPaused {#ReadStream.isPaused}

```ts
process.stdin.pause();
console.log(process.stdin.isPaused());   // true
```

## ReadStream.setEncoding {#ReadStream.setEncoding}

```ts
process.stdin.setEncoding('utf8');   // input is text already; for Node code that sets it
```

## ReadStream.ref {#ReadStream.ref}

```ts
process.stdin.on('data', (text) => console.log(text));
process.stdin.unref();
setTimeout(() => process.stdin.ref(), 5000);
```

## ReadStream.unref {#ReadStream.unref}

```ts
process.stdin.on('data', (text) => console.log(text));
process.stdin.unref();   // listening does not keep the program alive
```

## ReadStream.on {#ReadStream.on}

```ts
process.stdin.setRawMode(true);
process.stdin.on('keydown', (event) => {
    if (event.key === 'q') process.exit(0);
});
process.stdin.on('paste', (event) => console.log(`pasted ${event.text.length} characters`));
```

## ReadStream.addListener {#ReadStream.addListener}

```ts
process.stdin.addListener('data', (text: string) => console.log(text));
```

## ReadStream.once {#ReadStream.once}

```ts
process.stdin.once('data', (answer: string) => {
    console.log(`you said ${answer.trim()}`);
    process.stdin.pause();
});
```

## ReadStream.off {#ReadStream.off}

```ts
const echo = (text: string) => console.log(text);
process.stdin.on('data', echo);
process.stdin.off('data', echo);
```

## ReadStream.removeListener {#ReadStream.removeListener}

```ts
const echo = (text: string) => console.log(text);
process.stdin.on('data', echo);
process.stdin.removeListener('data', echo);
```

## ReadStream.removeAllListeners {#ReadStream.removeAllListeners}

```ts
process.stdin.removeAllListeners('keydown');
```

## ReadStream.emit {#ReadStream.emit}

```ts
process.stdin.on('data', (text) => console.log(text));
process.stdin.emit('data', 'as if typed\n');
```

## ReadStream.listenerCount {#ReadStream.listenerCount}

```ts
console.log(process.stdin.listenerCount('data'));
```

## WriteStream {#WriteStream}

```ts
import { WriteStream } from 'tty';
import screen from 'screen';

const handle = screen.getConsole(1);
const out = new WriteStream(handle, handle.getStdout(), 1);
out.write('Hello, console 1!\n');
```

## WriteStream.fd {#WriteStream.fd}

```ts
console.log(process.stdout.fd, process.stderr.fd);   // 1 2
```

## WriteStream.isTTY {#WriteStream.isTTY}

```ts
import { CSI } from 'tty';

if (process.stdout.isTTY) process.stdout.write(CSI.color(10) + 'green' + CSI.reset + '\n');
else process.stdout.write('green\n');   // no escape sequences into a pipe
```

## WriteStream.writable {#WriteStream.writable}

```ts
if (process.stdout.writable) process.stdout.write('ok\n');
```

## WriteStream.cork {#WriteStream.cork}

```ts
process.stdout.cork();   // collect the writes …
for (let row = 0; row < 10; row++) process.stdout.write(`row ${row}\n`);
process.stdout.uncork();   // … and send them at once
```

## WriteStream.uncork {#WriteStream.uncork}

```ts
process.stdout.cork();
process.stdout.write('one ');
process.stdout.write('go\n');
process.stdout.uncork();
```

## WriteStream.writableCorked {#WriteStream.writableCorked}

```ts
process.stdout.cork();
console.log(process.stdout.writableCorked);   // 1
process.stdout.uncork();
```

## WriteStream.end {#WriteStream.end}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);   // a virtual TTY, shown nowhere
tty.stdout.end?.('last words\n');
```

## WriteStream.columns {#WriteStream.columns}

```ts
process.stdout.write('-'.repeat(process.stdout.columns) + '\n');   // a full-width rule
```

## WriteStream.rows {#WriteStream.rows}

```ts
console.log(`${process.stdout.rows} rows`);
```

## WriteStream.cursorTo {#WriteStream.cursorTo}

```ts
process.stdout.cursorTo(0, 0);
process.stdout.write('top left');
```

## WriteStream.moveCursor {#WriteStream.moveCursor}

```ts
process.stdout.write('abc');
process.stdout.moveCursor(-1, 0);
process.stdout.write('X\n');   // abX
```

## WriteStream.clearLine {#WriteStream.clearLine}

```ts
process.stdout.write('working…');
process.stdout.clearLine(0);
process.stdout.cursorTo(0);
process.stdout.write('done\n');
```

## WriteStream.clearScreenDown {#WriteStream.clearScreenDown}

```ts
process.stdout.cursorTo(0, 3);
process.stdout.clearScreenDown();
```

## WriteStream.getWindowSize {#WriteStream.getWindowSize}

```ts
const [columns, rows] = process.stdout.getWindowSize();
console.log(columns, rows);
```

## WriteStream.hasColors {#WriteStream.hasColors}

```ts
console.log(process.stdout.hasColors() ? 'colours' : 'black and white');
```

## WriteStream.getColorDepth {#WriteStream.getColorDepth}

```ts
console.log(process.stdout.getColorDepth());   // 4: 16 colours
```

## WriteStream.getPaletteColor {#WriteStream.getPaletteColor}

```ts
console.log(process.stdout.getPaletteColor(1)?.toString());   // what colour 1 (red) shows
```

## WriteStream.hasFramebuffer {#WriteStream.hasFramebuffer}

```ts
if (process.stdout.hasFramebuffer?.()) console.log('this screen can show pixels');
```

## WriteStream.openFramebuffer {#WriteStream.openFramebuffer}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
fb.clear(15);
```

## WriteStream.on {#WriteStream.on}

```ts
process.stdout.on('resize', () => console.log(`now ${process.stdout.columns} × ${process.stdout.rows}`));
```

## WriteStream.addListener {#WriteStream.addListener}

```ts
process.stdout.addListener('resize', () => console.log('resized'));
```

## WriteStream.once {#WriteStream.once}

```ts
process.stdout.once('resize', () => console.log('resized once'));
```

## WriteStream.off {#WriteStream.off}

```ts
const redraw = () => console.log('redraw');
process.stdout.on('resize', redraw);
process.stdout.off('resize', redraw);
```

## WriteStream.removeListener {#WriteStream.removeListener}

```ts
const redraw = () => console.log('redraw');
process.stdout.on('resize', redraw);
process.stdout.removeListener('resize', redraw);
```

## WriteStream.removeAllListeners {#WriteStream.removeAllListeners}

```ts
process.stdout.removeAllListeners('resize');
```

## WriteStream.emit {#WriteStream.emit}

```ts
process.stdout.on('resize', () => console.log('redraw'));
process.stdout.emit('resize');   // redraw now
```

## WriteStream.listenerCount {#WriteStream.listenerCount}

```ts
console.log(process.stdout.listenerCount('resize'));
```

## WriteStream.write {#WriteStream.write}

```ts
process.stdout.write('no newline here');
process.stdout.write('\n', () => console.log('flushed'));
```

## CSI {#CSI}

```ts
import { CSI } from 'tty';

process.stdout.write(CSI.clearScreen + CSI.home + CSI.color(11) + 'Yellow title' + CSI.reset + '\n');
```

## decodeInput {#decodeInput}

```ts
import { decodeInput } from 'tty';

for (const input of decodeInput('a\x1b[A')) console.log(input.type, input.type === 'keydown' ? input.code : '');
```

## InputType {#InputType}

```ts
import { InputType } from 'tty';

process.stdin.setRawMode(true);
process.stdin.on('data', () => {});
console.log(InputType.KEY_DOWN);   // 'keydown'
```

## MouseAction {#MouseAction}

```ts
import { CSI, MouseAction } from 'tty';

process.stdout.write(CSI.mouse(true));
process.stdin.setRawMode(true);
process.stdin.on('mouse', (event) => {
    if (event.action === MouseAction.SCROLL) console.log(event.direction < 0 ? 'up' : 'down');
});
```

## MouseButton {#MouseButton}

```ts
import { CSI, MouseButton } from 'tty';

process.stdout.write(CSI.mouse(true));
process.stdin.setRawMode(true);
process.stdin.on('mouse', (event) => {
    if (event.button === MouseButton.MIDDLE) console.log('middle click');
});
```

## Key {#Key}

```ts
import { Key } from 'tty';

process.stdin.setRawMode(true);
process.stdin.on('keydown', (event) => {
    if (event.code === Key.ENTER) console.log('enter');
});
```

## KeyboardFlag {#KeyboardFlag}

```ts
import { CSI, KeyboardFlag } from 'tty';

process.stdin.setRawMode(true);
process.stdout.write(CSI.pushKeyboardFlags(KeyboardFlag.DISAMBIGUATE | KeyboardFlag.REPORT_EVENT_TYPES));
process.on('exit', () => process.stdout.write(CSI.popKeyboardFlags()));
```

## isatty {#isatty}

```ts
import { isatty } from 'tty';

if (!isatty(1)) console.log('output goes to a pipe or a file');
```

## TtyHandle.getId {#TtyHandle.getId}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(`console 1 is TTY ${console1.getId()}`);
```

## TtyHandle.getStdin {#TtyHandle.getStdin}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console1.getStdin().write('ls\n');   // as if typed on console 1
```

## TtyHandle.getStdout {#TtyHandle.getStdout}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console1.getStdout().write('A message on console 1\n');
```

## TtyHandle.getStderr {#TtyHandle.getStderr}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console1.getStderr().write('An error on console 1\n');
```

## TtyHandle.isRaw {#TtyHandle.isRaw}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.isRaw() ? 'a full-screen program runs there' : 'line input');
```

## TtyHandle.setRaw {#TtyHandle.setRaw}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console1.setRaw(false);   // back to line editing
```

## TtyHandle.getSize {#TtyHandle.getSize}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
const { columns, rows } = console1.getSize();
console.log(columns, rows);
```

## TtyHandle.isColor {#TtyHandle.isColor}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.isColor());
```

## TtyHandle.getCursorColumn {#TtyHandle.getCursorColumn}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.getCursorColumn());
```

## TtyHandle.getModes {#TtyHandle.getModes}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(JSON.stringify(console1.getModes() ?? ''));   // e.g. the alternate screen's sequence
```

## TtyHandle.isMousePixels {#TtyHandle.isMousePixels}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.isMousePixels());
```

## TtyHandle.getPaletteColor {#TtyHandle.getPaletteColor}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
const rgb = console1.getPaletteColor(14);   // 0xRRGGBB
if (rgb !== undefined) console.log(`#${rgb.toString(16).padStart(6, '0')}`);
```

## TtyHandle.setSize {#TtyHandle.setSize}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);
tty.handle.setSize(40, 12);
```

## TtyHandle.isResizable {#TtyHandle.isResizable}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.isResizable());   // false: a screen's size is fixed
```

## TtyHandle.hasFramebuffer {#TtyHandle.hasFramebuffer}

```ts
import screen from 'screen';

const console1 = screen.getConsole(1);   // a TtyHandle
console.log(console1.hasFramebuffer());   // true
```

## TtyHandle.openFramebuffer {#TtyHandle.openFramebuffer}

```ts
import screen from 'screen';

const fb = screen.getConsole(0).openFramebuffer();   // as the foreground program of console 0
fb.clear(0);
```

## PipeHandle.getId {#PipeHandle.getId}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(pipe.getId());
```

## PipeHandle.read {#PipeHandle.read}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
const text = pipe.read();   // waits for output
console.log(text);
```

## PipeHandle.tryRead {#PipeHandle.tryRead}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(pipe.tryRead() ?? '(nothing yet)');
```

## PipeHandle.write {#PipeHandle.write}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
pipe.write('\x1b[2J\x1b[Hcleared by another program\n');
```

## PipeHandle.isFull {#PipeHandle.isFull}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
if (pipe.isFull()) pipe.waitDrain();
pipe.write('next line\n');
```

## PipeHandle.getCapacity {#PipeHandle.getCapacity}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(`buffers ${pipe.getCapacity()} characters`);
```

## PipeHandle.waitDrain {#PipeHandle.waitDrain}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
for (let i = 0; i < 1000; i++) {
    if (!pipe.write(`${i}\n`)) pipe.waitDrain();
}
```

## PipeHandle.notifyDrain {#PipeHandle.notifyDrain}

```ts
import system from 'system';
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();
system.once('pipe_drain', () => pipe.write('more\n'));
pipe.notifyDrain();
```

## PipeHandle.notifyReadable {#PipeHandle.notifyReadable}

```ts
import system from 'system';
import screen from 'screen';

const pipe = screen.getConsole(1).getStdin();
system.once('pipe_readable', () => console.log(pipe.tryRead()));
pipe.notifyReadable();
```

## PipeHandle.acknowledge {#PipeHandle.acknowledge}

```ts
import system from 'system';
import screen from 'screen';

const pipe = screen.getConsole(1).getStdin();
system.on('pipe_data', (id, data) => {
    if (id !== pipe.getId()) return;
    console.log(data);
    pipe.acknowledge();   // ready for the next one
});
pipe.setFlowing(true);
```

## PipeHandle.setFlowing {#PipeHandle.setFlowing}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
pipe.setFlowing(true);   // pipe_data events instead of read()
```

## PipeHandle.isFlowing {#PipeHandle.isFlowing}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(pipe.isFlowing());
```

## PipeHandle.end {#PipeHandle.end}

```ts
import { TTY } from 'tty';

const tty = new TTY(51, 19);
tty.handle.getStdin().end();   // programs on it read the end of input
```

## PipeHandle.isEnded {#PipeHandle.isEnded}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(pipe.isEnded());
```

## PipeHandle.getBuffered {#PipeHandle.getBuffered}

```ts
import screen from 'screen';

const pipe = screen.getConsole(1).getStdout();   // a PipeHandle: what programs on console 1 write
console.log(`${pipe.getBuffered()} characters waiting`);
```

## FramebufferHandle.getSize {#FramebufferHandle.getSize}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const { width, height, columns, rows } = fb.getSize();   // pixels and cells
console.log(width, height, columns, rows);
```

## FramebufferHandle.isColor {#FramebufferHandle.isColor}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const fg = fb.isColor() ? 14 : 15;   // orange, or white on a basic computer
fb.fill(0, 0, 20, 20, fg);
```

## FramebufferHandle.isOpen {#FramebufferHandle.isOpen}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
fb.close();
console.log(fb.isOpen());   // false
```

## FramebufferHandle.setPixels {#FramebufferHandle.setPixels}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const sprite = new Uint8Array(8 * 8).fill(14);   // an 8 × 8 orange square
fb.setPixels(10, 10, 8, 8, sprite);
```

## FramebufferHandle.getPixels {#FramebufferHandle.getPixels}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const under = fb.getPixels(10, 10, 8, 8);   // save what is under the sprite
fb.fill(10, 10, 8, 8, 14);
fb.setPixels(10, 10, 8, 8, under);   // and restore it
```

## FramebufferHandle.fill {#FramebufferHandle.fill}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const { width } = fb.getSize();
fb.fill(0, 0, width, 9, 4);   // a blue bar one cell high
```

## FramebufferHandle.clear {#FramebufferHandle.clear}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
fb.clear();   // colour 0
```

## FramebufferHandle.getFont {#FramebufferHandle.getFont}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
const font = fb.getFont();
const glyph = font.subarray(65 * 9, 66 * 9);   // the rows of 'A'
glyph.forEach((bits, row) => {
    for (let x = 0; x < 6; x++) if (bits & (1 << x)) fb.fill(x, row, 1, 1, 15);
});
```

## FramebufferHandle.getPaletteColor {#FramebufferHandle.getPaletteColor}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
console.log(fb.getPaletteColor(4).toString(16));   // 0xRRGGBB
```

## FramebufferHandle.setPaletteColor {#FramebufferHandle.setPaletteColor}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
for (let i = 0; i < 16; i++) fb.setPaletteColor(i, i * 0x111111);   // 16 greys
fb.fill(0, 0, 16, 16, 8);
```

## FramebufferHandle.resetPalette {#FramebufferHandle.resetPalette}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
fb.setPaletteColor(0, 0x202040);
fb.resetPalette();
```

## FramebufferHandle.close {#FramebufferHandle.close}

```ts
const fb = process.stdout.openFramebuffer!();   // the display, until close() or the program's end
fb.clear(4);
setTimeout(() => fb.close(), 3000);   // the TTY shows again
```

