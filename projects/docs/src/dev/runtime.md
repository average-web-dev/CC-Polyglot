---
title: The runtime model
description: "How programs run inside a computer: processes, the kernel, modules, events, blocking calls and values."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# The runtime model

How a computer runs programs, from the engine up to the ROM. The API of each module is in the reference; this page
is about what holds them together.

## Globals, like Node

The engine injects only `require`; init (`/rom/os/init.ts`) adds `process`, `console`, the timer functions
(`setTimeout`/`clearTimeout`/`setInterval`/`clearInterval`/`setImmediate`/`clearImmediate`) and `queueMicrotask`
(`/rom/lib/internal/globals`, also `require('process')` / `require('console')` / `require('timers')`, same
objects). The web-standard globals (`TextEncoder`, `TextDecoder`, `atob`, `btoa`, `URL`, `URLSearchParams`,
`DOMException`, `Event`, `CustomEvent`, `EventTarget`, `AbortController`, `AbortSignal`, `structuredClone`, `fetch`,
`Request`, `Response`, `Headers`, `WebSocket`, `MessageEvent`, `CloseEvent`, `Audio`, `MediaError`, the ES2026
`Uint8Array` base64 / hex methods) and `console` are installed **lazily** by the same file: an accessor that
`require`s `/rom/lib/internal/<module>` on first read and then turns into a plain value. A new one goes into
`lazyGlobals(…)` there, `GraalJSSandboxTest.INIT_GLOBALS` (which pins the list) and `types/web.d.ts`. They follow
the web standards, not Node (no `Buffer`; `fetch` has no streams / `Blob` / `FormData`). There is no
`print`/`write` (use `console.log` / `process.stdout.write`) and no global `sleep` (`require('system').sleep(ticks)`).

## Processes

Every process (a program run, the shell, a service; pid 0 is the root = init + OS) runs in the
runtime of its program's language. A JS process is a GraalJS context of its own from one shared `Engine`, on its own
virtual thread, without host access (`TruffleEngine`). Its loop runs tasks (events, timers, I/O completions, signals) and drains microtasks. **Processes share no objects:**
what crosses processes is an immutable `ScriptValue`: a queued native event is converted once and shared by every
listening process (one that cannot be converted is logged and dropped), `system.emit` to listeners of another
process, kernel messages and modem payloads likewise (made through `JsValues`; uncloneable values throw
`DataCloneError` at the sender); each process makes its own JS objects from it. Listeners of the emitting process get
references. Between languages the value model decides the shape: a Lua table that is neither a list nor string-keyed
(mixed, `{ 'a', x = 1 }`, or with gaps, `{ [1] = 'a', [3] = 'c' }`) arrives in JS as a `Map` with its number keys,
in events, kernel messages and modem payloads alike (see [Lua on Cobalt](#lua-on-cobalt-phase-20)).

## Kernel

(`core/kernel`): a Java `Kernel` per computer owns the process table (`KernelProcess`: pid, ppid, pgid,
sid, argv, cwd, tty, state, service, background, caught signals), the rules for sessions / groups, each TTY's
session and foreground group, `Signal` (numbers, messages, default actions), `kill` / `killGroup` and Ctrl+C /
Ctrl+Z (`routeInput`, once the OS called `handleSignals()`). It decides; the language runtime delivers through a
`ProcessRuntime` per process (`terminate`, `stop`, `resume`, `signal`, `interrupt`, `close`). `CpuPermit` (one
holder per computer, fair) and the watchdog (soft `interrupt`, hard `close` of only the holder; the root's work
before the OS's `endBoot()` gets 60 s instead of 7 s) run per process. A process's `'exit'` listeners run in the
permit hold of the task that ended it: after the watchdog's first step they have only what is left until the second. A runtime reports how a process ended with `Kernel.exited(pid, code, signal)` (recorded on
`KernelProcess.exitCode()`). The kernel knows no language (`ArchitectureTest`). ROM library code reaches the kernel through
the native `internal/kernel` (`spawn`, `start`, `exit`, `info`, `list`, `kill`, `killGroup`, `foreground`, …; types
`kernel.d.ts`).

## Boot (19.6)

The kernel boots the Java `Firmware` first. It picks the boot target (`ComputerEnvironment.os()`
= `os` in `computers.json`, else the server's `default_os`, else the first target; an unknown name boots the
default with the notice `firmware: unknown OS '<name>', booting <id>`), collects the boot entries (the target's
init, `/boot.<ext>` on the computer and on every disk, resolved through the registry), shows the boot menu on
console 0's TTY when there is more than one (5 s countdown, arrows + Enter), makes the entry's language the main
language and starts pid 0 with it (`IMachine.Factory.create(env, Kernel.Exec)`, `Kernel.startRoot`). The JS
runtime runs every JS root through `/rom/os/init.js` (`JsRuntime.ROOT_LAUNCHER`): globals, module paths, then
`/rom/os/index.ts` (with the banner) or the boot entry. There is no engine choice any more (a stored `engine` key
is dropped); GraalJS is the JS language's engine.

## Rights

Are checked in Java for the **calling process** (`Kernel.caller()`; `IAPIEnvironment.callingProcess()`
for core APIs), failing with `EPERM`: `internal/kernel`'s setters, `start` / `exit` / `catchSignal` only for the
caller and its descendants (`Kernel.mayControl`), `setForeground` only from the TTY's session and for a group of it
(`mayControlTty`), `handleSignals` root only (so the service manager is started by init, or without the OS by a
test's root code: `internal/services.startManager()`), `internal/peripheral.nameDevice` / `unnameDevice`
root only. `FileSystem.mount` / `mountWritable` refuse any location inside `/rom`.

The caller is the host's process running on the current thread. A runtime whose processes do not run on the shared
host (the test language `lang.test`) makes every native call through `Kernel.callAs(pid, action)`, which names the
caller for that call (per kernel and thread); otherwise the call counts as the root's. The conformance case
`proc.caller` checks it for every language.

## Module layout (#62)

Every native (Java) module is `internal/<name>` (`@cc.module internal/<name>` +
`getNames()`: `internal/fs`, `internal/redstone`, `internal/screen`, `internal/http`, `internal/turtle`,
`internal/pocket`, `internal/commands`, `internal/system`, `internal/peripheral`, `internal/pty`; `internal/codec`
with hand-written types; the engine's
`internal/async`, `internal/loop`, `internal/events`, `internal/process` from `runtime.js`; `internal/kernel` is
`KernelAPI`), each with an `internal/<name>/promises` flavour. Programs use the **ROM module**
`/rom/lib/<name>.ts` (+ `<name>/promises.ts`) that passes the native functions on and owns the public type
(`types/<name>.d.ts`). `turtle` / `pocket` / `commands` only exist with their hardware (`JsModules.HARDWARE_MODULES`:
`MODULE_NOT_FOUND` when `internal/<name>` is missing). `http` has no public wrapper (programs use `fetch`). Node
names mean Node's modules: `events` is Node's `EventEmitter` module (the module *is* the class), `os` is Node's
`os`, `path` is Node's POSIX `path`. Every module may require the native `internal/*` modules (they come before
files on `require.paths`); the ROM wrappers stay the public modules. Native module objects have a null prototype.
The ROM's JS helpers in `/rom/lib/internal` are plain modules (by path, or by bare name when `/rom/lib` is on
`require.paths`). Running and describing programs pass absolute paths they resolved themselves (`findProgram`,
`resolveProgram`, `commandAt`), never a bare id.

## ES modules

Native ES modules (`import` / `export`, top-level `await`, `import()`), loaded through a read-only
polyglot file system over the computer's mounts (`ModuleFileSystem`, `ModulePath`: `/`-separated computer paths,
`?query` = a fresh instance; no host files, sockets or other URI schemes). Bare specifiers resolve like `require`
(ROM core modules, `node:`, natives as made-up modules `/@native/<id>.js`, `require.paths`). `.mjs` is ESM, `.cjs`
CommonJS, a `.js` file is ESM when it has `import` / `export` declarations (`ModuleFormat`). `import` of a CommonJS
file goes through a made-up module whose default export is `module.exports` (or its `default` with `__esModule`)
and whose named exports are lexed from the source; `require` of an ES module evaluates it synchronously and returns
its namespace (or its `"module.exports"` export), throws its evaluation error each time (as Node) and
`ERR_REQUIRE_ASYNC_MODULE` for a graph with top-level await. A ROM module imported *by name* is read through a
builtin face (`/@builtin/rom/lib/fs.js`) whose default export is the namespace or `"module.exports"`; an import by
path has no default. ROM core modules (`process`, `console`, `util`, `readline`, `tty`, `term`, `geometry`,
`color`, …) resolve before `require.paths` and with a `node:` prefix (`JsModules.ROM_CORE_MODULES`).

## Jobs

(`internal/tty`, `child_process`): every job is a kernel process. `internal/tty` creates it
(`kernel.spawn`) and starts it with `kernel.start(pid, { program, env, stdin, stdout, stderr })` (each stream a TTY
handle, a pipe handle, `{ file, mode, maxSize? }` or `'ignore'`; other streams are bridged through a pipe the parent
copies from). The kernel picks the program's runtime (the language registry); the JS runtime runs the launcher
`/rom/os/process.js` when the ROM has it (else the program itself), whose `internal/tty.runChild` builds the child's
`Job` from `kernel.stdio()` and imports the program (`kernel.startInfo().program`) with `import()` (fresh every run);
`main` gets `argv.slice(2)` (a job's argv is `['bash', path, ...args]`). A program no language runs fails with
`ENOEXEC` (bash: "cannot execute: exec format error", status 126). So `process` (stdin/stdout/stderr, argv, cwd, env, exitCode, pid) always
means the calling program, and a child's `chdir` does not move its shell. The parent sees its children through the
machine's statuses (`cc:child` event, `reap`, blocking `waitChild(pipes?)`). Processes talk through kernel messages
(`send(pid, value)`, `receive`, `tryReceive`, `cc:message`). A job's children in its own session get SIGTERM when it
ends and SIGKILL 2 s later if still running (`Kernel.killOverdue`); other orphans are left alone. A broken pipe
sends its writer SIGPIPE.

## `child_process`

`spawn` / `spawnSync` / `exec` / `execSync` (`stdio`: `'pipe'` = native pipes, `'inherit'`,
`'ignore'`, an array per stream, or a TTY; `detached`, `env`, `input`) and `run(program, args, { tty?, cwd? })`
(waits with the caller's streams, returns the exit code). A job's streams are a TTY's, a native pipe's or a file's
(`internal/stream`; `isTTY` false for pipes and files), plus an optional controlling TTY.

## Signals and the process table

`system.processes()` / `process(pid)` (`ProcessInfo`: pid, ppid, pgid, sid,
argv, cwd, tty, startTime, state `'running' | 'stopped'`, service) and `system.Signal` (`SIGHUP` 1, `SIGINT` 2,
`SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10, `SIGUSR2` 12, `SIGTERM` 15, `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20) for
`process.kill(pid | -pgid, signal)` / `child.kill(signal)`. Signals have Node's default actions (end with
128 + number, no `'exit'` listeners after SIGKILL; stop: the process is parked; continue) unless the program
listens (`process.on('SIGTERM', …)`; not SIGKILL / SIGSTOP). Every TTY has a foreground process group: only it gets
the TTY's input, Ctrl+C in cooked mode sends it SIGINT, Ctrl+Z SIGTSTP (in raw mode Ctrl+C is the key `\x03`).
Interactive bash runs each command as a job in a new group in the foreground; non-interactive bash uses
`spawnSync`. There is deliberately **no** public `pullEvent` / `queueEvent`.

## Services (#68)

Jobs of the service manager, which runs in the root process and answers
`{ service: { id, op, name } }` messages (async logic); own session, no TTY, stdout/stderr appended to
`/var/log/<name>.log`; units in `/rom/services` / `/etc/services`; `service` module, `systemctl`. The OS
(`rom/os/index.ts`) runs a shell on every shown console that no program uses (`console_show` / `tty_released`;
`chvt`).

## Event bus

`system.on/once/off(event, listener)` (return the module), `system.emit`, `system.listenerCount`
over `internal/events`; `'processStart'` / `'processEnd'` are friendlier names of `process_start` / `process_end`.
Native events (`@Event` records → `EventMap`) are queued with `queueEvent(record)` from any thread and reach
listeners on a later tick. `system.emit(name, ...args)` delivers *script-defined* events synchronously to the
caller's listeners (Node semantics, returns "had listeners"); native names are rejected (`ERR_RESERVED_EVENT`),
custom ones are typed by augmenting `CustomEventMap`. `@Event` holders outside core must be registered with
`Events.register` (e.g. `PeripheralEvents` in `ModRegistry.register`), or scripts could emit them.

## Blocking calls look synchronous

A Java method returns a `MethodResult` with a destination (`TIMER` / `IO` /
`YIELD`); the calling process parks on its own thread (`HostProcess.park`) until the machine routes the event
that completes it. A blocked process runs nothing else meanwhile; other processes keep running. Main-thread work:
`@ScriptFunction(mainThread = true)` or `TaskCallback`; externally-completed work (the turtle command queue) uses
`TaskCompletion.await(taskId)` and the standard `task_complete` event. A failed blocking call (`task_complete` with
`ok = false`) throws a normal, catchable `Error`; its `ScriptError`'s code and fields (e.g. fs `code`, `path`) are
copied onto it (`NativeError`).

## Async (#35)

Blocking stays the default. Every native module `x` also exists as `require('x/promises')` with the
same functions returning real `Promise`s (`JsBridge`); objects returned through it get promise methods too. `async` / `await`, async
generators and `for await` are native; `require('async')` keeps `run(function* () {…})` (yield = await).
Unhandled rejections fail the process, as in Node ≥ 15 (bash prints it like any program error).

## Job lifetime (#46)

A process ends when its loop has no *ref'd* work left — pending blocking or `/promises`
operations, queued immediates/microtasks, ref'd timers, ref'd keep-alive handles (`internal/loop.handle(onOwnerDead?)`
/ `handleRef` / `handleClose`; tty holds one per `process.stdin` listener while stdin flows). `onOwnerDead` runs
once in the dying process when it ends before the handle was closed (not after SIGKILL): `fetch` / `WebSocket` use
it to abort the request of a program that was ended. Plain pending promises and `system.on` listeners don't count.
If `main()` returned a thenable, its rejection is the program's error (exit code 1). `process.exit()` ends the
program at once. Daemons that outlive their program are not supported; use services.

## The loop, compared with libuv

A process's loop (`HostProcess`) is language-neutral Java and works like libuv's, which Lua's async model (Phase
20.L, after Neovim's `vim.async`) relies on as well:

| libuv | `HostProcess` |
|---|---|
| the loop lives while ref'd handles and requests exist (`uv_loop_alive`) | the process ends once no task, pending operation, ref'd timer or ref'd handle is left (#46) |
| `uv_ref` / `uv_unref` | `ref` / `unref` of timers and `internal/loop` handles |
| timers phase | `Timer` tasks (the tick clock, `MachineTimers`) |
| pending callbacks / poll (finished I/O) | `Settle` (a finished operation), `Event` (native events, `pipe_data`), `Resume` |
| check phase (`setImmediate`) | `Immediate` tasks |
| close callbacks | exit listeners (`runExitListeners`), handles closed when the process ends |
| prepare / idle | none |
| a blocking call | `park`: the process waits for its operation |

The difference: one queue in arrival order instead of fixed phases, which programs do not see. There is no public
`uv`-like module in any language: timers, handles with `ref` / `unref`, callback operations, events and pipes with
back-pressure are what a program needs, and the sandbox has no raw file descriptors, sockets or threads.

## Timers (#45)

`setTimeout` & co. are ROM TypeScript (`timers`, `timers/promises`) over `internal/loop`. Delays
are rounded up to whole ticks (≥ 1 tick, so `setTimeout(cb, 0)` waits for the next tick); timers due in the same
tick run in due-time/creation order (`MachineTimers`). Callbacks run in the creating process; they return a
Node-like `Timeout` (`ref`/`unref`/`hasRef`/`refresh`/`close`, `Number(t)` = id).

## Return values

One value per call. `void` / `MethodResult.of()` is `undefined`, a `null` return (`@Nullable`,
typed `T | null`) is `null`, an `Optional` return (`T | undefined`) is its value or `undefined`. Actions in the
world return `Outcome<T>` (D9, 19.3c): `Outcome.done(v)` / `Outcome.nothing(v, reason)` both render as the value,
typed `T` ("nothing to do" is `false`, `0` or `null`, never an error); a failure in the world is thrown as
`ScriptError.state(code, message)` (`ERR_TURTLE_*`, `TurtleErrorCodes`). Turtle commands say which with
`TurtleCommandResult.success(…)` / `nothing(value, reason)` / `failure(code, message)`; the brain completes the
task with the outcome, or with the `ScriptError` that `TaskCompletion` throws.

**The Java type decides the script's** (decision 8/9 of the 0-based plan):
- A **record** is an object, its components the fields. Records are the rule for structured data: the type generator
  gives them an exact interface.
- A `ScriptObject<K, V>` is an object too, for fields that are really open (an item's components, a block's state);
  every `Map` inside it is an object as well. A `Detail<R>` (the details of items, blocks, fluids and entities) is a
  `ScriptObject` with the fields of an `@OpenFields` record plus those other mods' detail providers add.
- Any other `Map` is a JS `Map` (a Lua table), its number keys stay numbers (`inventory.list()`, `tanks()`).
- A `Set` of scalars is a JS `Set` (a Lua table mapping each item to `true`), such as the `tags` of the details; any
  other collection or array is an array.

**Indices count from 0 in Java and JS, from 1 in Lua.** A native marks every index or position with `@Index`
(`api.scripting.constraint`): a parameter (`select(@Index int slot)`), a result (`public @Index int getSelectedSlot()`),
a record component (`record CursorPosition(@Index int x, @Index int y)`, also in an `@Event` record) or a type inside
another (`Map<@Index Integer, Detail<ItemBasicDetail>>`, `List<@Index Integer>`). The generator turns that into an
`IndexShape` and shifts by the calling language's base (`IArguments.indexBase()`: `ValueArguments` from the binding,
0 for JS, 1 for Lua): arguments down before the constraints are checked, results up, also those of a main-thread task.
A range error of an index carries `index: true`, so a binding can show its bounds in its own count. A guest whose base
is not 0 shifts native events itself (`Guest.indexBase()`, `IndexShape.ofEvent(name)`). Code that reads `IArguments`
by hand uses `getIndex` / `optIndex`; a manual bound check throws `ArgumentError.indexRange`. A number without the
marker (a count, an id, a colour, a byte offset) is never shifted.

The value model has a variant for each: `MapValue` (an object), `KeyedValue` (a map), `SetValue` (a set), `ListValue`.
A JS object passed to Java becomes a read-only `ScriptObject`, a JS `Map` a `Map`, a JS `Set` a `Set`, so a value that
goes through Java and back keeps its kind.

## Values and errors (19.3a)

Arguments reach Java as plain values: a JS object is a read-only `ScriptObject` (a `Map<String,
Object>`), a JS `Map` a `Map`, a JS `Set` a `Set`, an array an unmodifiable 0-based `List<Object>` (holes `null`; `IArguments.getList` / `optList`, a `List<?>`
parameter; a `List<E>` parameter of strings, numbers, booleans, records or unions has each item converted, a bad item
failing at `name[i]`; an empty map, Lua's empty table, is an empty list), binary data a read-only `ByteBuffer`. A `ScriptValue` parameter (`IArguments.getValue`, typed
`unknown`) gets the immutable value model, used where a value is kept or crosses processes (modem payloads,
`system.emit`, kernel messages, `kernel.start` data). `ScriptValue.from(Object)` converts Java (records, maps,
collections, arrays, `Optional`, other objects as `Handle`s) within `ScriptValue.Limits` (depth, count; `LIMIT`)
and refuses cycles. `ScriptValues.getType` names neutral types (`nothing`, `number`, `list`, `map`, `bytes`, …).
Errors are a `ScriptError` (kind, code, message, fields) carried by `ScriptException`; the JS binding picks the
class: `ARGUMENT_TYPE` / `ARGUMENT_VALUE` → `TypeError`, `ARGUMENT_RANGE` / `LIMIT` → `RangeError`, code
`ERR_DATA_CLONE` → `DataCloneError` (code 25), else `Error`, with `code` and the fields as properties.
`ScriptValues.badArgument` / `badItem` / `badField` are `ARGUMENT_TYPE`. Method names are canonical (the Java name or
`@ScriptFunction(value)`); `@ScriptFunction(names = @ScriptName(language = "js", value = {…}))` replaces them in
one language (`NamedMethod.namesIn`, the tsdoclet uses the `js` names).

## Declared signatures (19.3b/c, #82)

A `@ScriptFunction`'s Java parameters are its signature, so it does not
take `IArguments` (only `PeripheralAPI.call`, which forwards a device method's arguments, and the dynamic dispatch
interfaces do); the generator (`core/asm`: `Generator`, `Signature`, `UnionParam`) checks the arguments and
raises `ArgumentError`s (kind `ARGUMENT_TYPE` / `_VALUE` / `_RANGE` with the fields `argument`, `name`, `path`,
`expected`, `actual`, `reason`, `min` / `max` / `integer`; parameter names come from `-parameters`, else `#n`).
- Several Java methods with one script name are overloads, tried most specific first; two that take the same
  arguments, or overlap without one being narrower, are refused when the class is generated (logged, the name is
  left out).
- `Optional<T>` is optional (absent, `undefined` and `null` are empty); `@Skippable Optional<T>` may also be left
  out in the middle: the next argument then fills the next parameter when its type fits that and not this one.
- A union is a sealed interface of records: a `@Wraps` record is made from a bare value of its one component's
  type, any other record (an options record, `@ScriptOptions`) from an object; the argument's type picks the
  variant (`string | options`). Record components may be unions too (`core.util.ScriptUnion`).
- Varargs are the rest of the arguments; `ScriptCallback<T>` takes a JS function that native code calls once,
  later, from any thread (`call(value)` / `close()`; the process stays alive until then).
- Constraints on parameters and record components: `@Range(min, max)` (a finite number; bare `@Range` replaces `checkFinite`), `@IntegerValued`, `@OneOf(values,
  ignoreCase)`, `@NonEmpty`, `@MaxLength` (`api.scripting.constraint`, checked by `core.util.Constraints`).
- The JS binding words argument errors as Node's (`JsArgumentErrors`: `ERR_INVALID_ARG_TYPE`,
  `ERR_INVALID_ARG_VALUE`, `ERR_OUT_OF_RANGE`, "Received …" from the JS value); an error without a parameter name
  (hand-parsed `IArguments`) keeps its text, with the function's name added (`bad argument #1 to 'fn' (…)`). A
  device method's errors through `peripheral.call` are `ArgumentError.forwarded` (`function`, `offset`): they name
  the method and describe its own arguments; a promise operation's errors are worded from its call.

## Binary data (#66)

`Uint8Array`, no Node `Buffer`. `byte[]` and `ByteBuffer` become a fresh `Uint8Array`; any
`ArrayBuffer`, typed array or `DataView` from JS becomes a read-only `ByteBuffer` copy (also inside objects, e.g.
modem payloads). `IArguments.getBytes` / `optBytes` / `getBytesCoerced` (and `ByteBuffer` parameters) also accept
a string (Latin-1). Text stays `String`: decode/encode explicitly where bytes are text.

## `fs`

Follows Node.js semantics and signatures (options objects, `withFileTypes`, `recursive`, Node error codes;
`readFile` without an encoding returns a `Uint8Array`); CC-specific calls (`getDrive`, `getFreeSpace`, …) are
extensions. `FSAPI` defines every operation once, blocking, under Node's name without `Sync` (`internal/fs.readFile`,
`internal/fs/promises.readFile`); the ROM's `fs` exports it as `readFileSync` and builds the callback `readFile` on
the promise form (types: `FsSyncForms` / `FsCallbackForms` in `types/fs.d.ts`).

## Stdio (#34)

Is ROM TypeScript in `/rom/lib`: `process`, `console`, `util`, `readline` (+`/promises`), `tty`,
`term`. `process` follows Node's API strictly; everything beyond it (cursor, colour indices, palette, blit,
`readKey` / `readInput`) is on `Term`. `tty` has Node's `ReadStream` / `WriteStream` over native TTYs plus the
`TTY` class. While a `ReadStream` flows, the TTY pushes what can be read as `pipe_data` events; input typed while
stdin is paused stays in the TTY. Keys: browser-like `'keydown'` / `'keyup'` (`TtyKeyInput`; compare `code`
against the `Key` constants); no Node `'keypress'`. In raw mode on a device TTY the stream asks for the kitty
protocol, while `'data'` / `readSync` still get legacy bytes. The decoding (keys, mouse reports, pastes, input in
pieces, back to the legacy encoding) is Java's `KeyDecoder` behind the native `internal/input`, shared by every
language (Q21); `/rom/lib/internal/keys` holds the constants and wraps it. `readline.Interface#question` without a
callback blocks; `readline/promises` returns a promise. readline's line editor (the line, the editing keys, history
browsing, Tab completion's insertion and listing, the drawing) is Java's `LineEditor` behind `internal/lineeditor`,
shared with Lua's `readline`; each call returns what to write and what the wrapper does next (accept the line, ask
the completer, browse the history the wrapper keeps …).

## TTYs (#50)

Are native (`core/tty`): a pair of pipes plus a line discipline (cooked: echo, editing, Ctrl+U/D/C;
raw: passed through), created virtually (`internal/pty`) or owned by a device (a computer's `Screen` with virtual
consoles, Alt+1…9; monitors through `monitor.getTty()`). A `TerminalEmulator` renders the output (VT-style, ANSI
colours 0–15 = the 16 CC colours, OSC 4 palette per console, the blit sequence, the alternate screen, scrollback),
an `InputEncoder` encodes keys, pastes and the mouse (legacy VT bytes, or the kitty protocol in raw mode; mouse in
cells or, with mode 1016, in pixels). Keys, characters, pastes and the mouse reach the screen through
`EventComputerInput` and are **not** queued as events. A TTY that changes size queues `tty_resize(tty)` →
`'resize'`. There is no native `term`: the ROM's `Term` draws by writing ANSI, and `tty.CSI` (`internal/csi`)
holds the escape sequences (no raw `'\x1b[…'` in ROM code). The table above lists the classes.

## Computer log

For debugging, a computer can write a plain-text log (`core.computer.ComputerLog`, set with `Computer.setLog`;
`ServerComputer` makes it from `/ccpolyglot log` or the server option `log_computers`, in
`<world>/cc_polyglot/logs/computer-<id>.log`, rotated at 1 MiB). It is language-neutral and hooks in below the
runtimes: each console's `TerminalEmulator` reports the lines it shows once a newline ends them
(`setLineListener`: rendered text, wrapped rows joined, nothing from the alternate screen, so input that is not
echoed never reaches it), a `Kernel.ProcessWatcher` in `ComputerExecutor` logs starts, stops, ends (with the signal)
and failures, and `displayFailure` the computer's own errors. A runtime reports why a process failed with
`Kernel.failed(pid, report)` (`HostProcess` does for every guest failure, with the stack), also when the ROM already
showed the short form on the program's stderr.

## Devices (#61, #89)

Every peripheral has an id like computers and disks (`monitor_3`) plus a UUID, the same on
every computer and stored with the device (`DeviceIds`). `PeripheralAPI` keeps **one registry** for devices on the
sides, devices a peripheral attaches (`IComputerAccess.attachDevice`; wired modems attach their network's) and devices
on no side (`Environment.setDevice(id, peripheral)`, `ServerComputer.setDevice`: a turtle's modules, by the id
`DeviceIds.upgradeId` keeps in the module's item). The
ROM's `peripheral` takes an id, a `/dev` path, a UUID or a side; the OS names devices in `/dev` per type
(`/dev/monitor0`, `/dev/by-uuid/<uuid>`) and emits `device_attach` / `device_detach`. The native keeps the names:
the OS calls `nameDevice` / `unnameDevice` (root only), which write the files; `resolve(idOrPath)` and `getPath(id)`
answer the lookup for every language, so no language reads the JSON files.

## Networking (M5, #70)

`dgram` sockets send datagrams `{ dgram: 1, src, dst, sport, dport, id, ttl, data }` as
modem messages on one channel (`internal/net` `CHANNEL`) through the computer's side modems; the address is the
computer id, `(src, id)` dedupes copies, `ttl` bounds repeaters. Every OS answers echo (port 7) and hostname
queries (port 53) through `internal/netd`; without the OS a test calls `require('/rom/lib/internal/netd').start()`.
Datagrams to the own computer use the event `net_loopback`. Gametests with several computers use ids 2–28.

`rednet` and `gps` speak CC: Tweaked's wire format (20.7, the user's decision), so CraftOS computers and ours
understand each other in both directions; they use the modem helpers of `internal/net` (`openChannel(channel)`,
`keepOpen`, `transmitRaw`, `isOwn`, `distanceOf`), not datagrams:

- rednet (`internal/rednet`): a message `{ nMessageID, nRecipient, nSender, message, sProtocol }` goes out on the
  recipient's channel (`id % 65500`, 65535 for a broadcast) and again on 65533 (`CHANNEL_REPEAT`), the reply channel
  the sender's id channel. Receivers listen on 65533 alone (CC's senders copy every message there, and the channel is
  `internal/net`'s, open anyway), filter by `nRecipient` and drop an id seen in the last 9.5 seconds (their own ids
  too). Lookups are CC's: protocol `dns`, `{ sType = "lookup" | "lookup response", sProtocol, sHostname }`, which
  `receive` sees as messages as in CC. A message to the own id or a broadcast also reaches the computer's other
  programs (event `rednet_loopback`), not CraftOS on the same computer: a modem does not hear its own computer, and
  this needs no local path (the user's decision). `relay()` passes messages on as CC's `repeat` does (on 65533 and the
  recipient's channel, once per id in 30 seconds); the `rednet-repeat` service runs it beside the datagram relay.
- gps (`internal/gps`): a client opens 65534 (`CHANNEL_GPS`) where it is closed, sends `"PING"` with 65534 as reply
  channel and takes answers `{ x, y, z }` with a distance; a host answers a `"PING"` that came with a distance on the
  modem it came by, on its reply channel. Wired modems measure no distance, so GPS needs wireless ones.
- chat (`internal/chat`, the program `chat`): CC's chat messages over rednet protocol `chat` (`login` / `chat` /
  `logout` from a client, `text` / `kick` from the host, pings both ways, a random `nUserID` per user), so a room
  takes CraftOS's `chat` and ours alike; the host answers commands (`/me`, `/nick`, `/users`, `/help`) as CC's does.

Wireless gametests whose hosts answer anyone (`Net_Test.Gps`, `Craftos_Test.Network`, `Craftos_Test.Mixed_network`)
run in batches of their own and remove their modems at the end (`removeWirelessModemsAtEnd`).

Lua's `dgram`, `dns`, `rednet` and `gps` (L5d) are the same layers written in Lua (`internal/net.lua` & co.) on the
same wire, so JS and Lua programs talk to each other; the answers of a computer stay the OS's (`internal/netd`, JS).
Their surface is Lua's (L7): `dns.toip` after LuaSocket, `rednet` in CC's form (several results), `dgram` after
LuaSocket's UDP (M3: `dgram.udp()`, `setsockname` / `sendto` / `receivefrom` / `setoption`, no events, datagrams queued
until read); the waiting functions wait in the calling task. Node's event socket stays as `internal/dgram_socket`,
which `dgram` and the hostname queries build on.

## Turtle command queue

(`TurtleBrain`): one FIFO queue per turtle for all processes (at most 16 commands). Each
entry carries the pid that queued it; a `Kernel.ProcessWatcher` drops the entries of a process that ended before
they started, and all entries when the kernel closes. A command that started finishes.

## Sandbox

Every process is a GraalJS context without host access (`TruffleEngine`: `SandboxPolicy.TRUSTED` plus
own hardening; `JsContexts` adds the `js.*` options); the allowed globals are pinned by `GraalJSSandboxTest`, the
escape attempts are the conformance suite's `escape.*` cases ([Testing](testing.md#conformance-suite)). Rights
are checked in Java for the calling process, not by hiding modules. Built-ins are not frozen (#84): a program that
changes them changes only its own context's (`GraalJSProcessTest.a_process_has_its_own_built_ins`).

## Lua on Cobalt (Phase 20)

Lua is the second built-in language (other languages come from addon mods). It runs on
[Cobalt](https://github.com/cc-tweaked/Cobalt), a Lua 5.2 VM in plain Java, in `lang.lua`:

- `LuaProvider` (id `lua`, extension `.lua`, shebang name `lua`) makes a `LuaRuntime` per computer. Each process is a
  `LuaGuest` on the shared host (`HostMachine` / `HostProcess`), like a GraalJS process: its own thread, the CPU
  permit, the watchdog, signals' default actions, the exit code.
- A guest is a Cobalt `LuaState` with the base, table, string, coroutine, math and utf8 libraries, and CC's `debug`
  and `bit32`: no `io` or `os` from Cobalt, no access to host classes. `debug` reaches nothing outside the state:
  the Java object behind a handle is kept in Java (`LuaBridge.handles`, by table identity), not in a metatable that
  `debug.getmetatable` could open; the escape cases of the conformance suite look through `debug`.
- Stopping Lua code (the watchdog, Ctrl+C, SIGKILL) sets Cobalt's interrupt flag. Its handler throws `Stop`, an
  `Error` that `pcall` does not catch, so a script cannot swallow it.
- The loop is the host's, as for JS (20.L, Q22). Every task of the loop calls an entry point of
  `lang/lua/runtime.lua` (the main chunk, an event, a timer, an immediate, a settled operation, a caught signal),
  which runs the script's code as a **top-level task** of `internal/async`: a coroutine that yields only to wait.
  `await` resumes it from a callback through a ready queue, which is drained before the entry point returns (JS's
  microtasks). A listener and a timer callback are tasks of their own, so `await` works everywhere. The main task
  holds a handle until it completes; after that the process ends as a JS one does, once nothing ref'd is left
  (timers, handles, pending operations), with `process.exitCode`.
- `LuaBridge` makes native modules tables of functions (`require("internal/fs")`) and returned Java objects tables of
  their methods (the object kept on the Java side). A blocking call parks the process until the host completes it,
  as in JS: it does not yield, so there is one kind of yield only (the tasks'). `internal/loop.call(callback, fn, …)`
  starts a native call without waiting (`LuaBridge.callAsync`, `HostProcess.parkPromise`) and calls
  `callback(nil, results…)` or `callback(err)` as a task once it settles; `async.await(1, loop.call, fn, …)` waits
  for it. Results follow CC: an `Outcome.Nothing` is `value, reason`.
- Natives raise their errors (Q26 of 20.L). The Lua libraries over them follow Lua's style since L6 (Q1): a
  failure a program must expect comes back as `nil, err` (`http.request`, `storage`, `child_process`; more modules
  follow with L7), a misuse is raised; `internal/errors.isSystemError` tells a system error (`ENOENT`, …) from a
  misuse. A failed native call raises an error object: a table with `name` (JS's class for it: `TypeError`, `RangeError`, `DataCloneError`, else
  `Error`), `code` (an argument error without one gets JS's `ERR_INVALID_ARG_TYPE`, `ERR_INVALID_ARG_VALUE`,
  `ERR_OUT_OF_RANGE`), `message` in Lua's words (an argument error as CC words it:
  `bad argument #1 to 'readFile' (string expected, got nil)`), `kind` (`ScriptError.Kind` by name), the error's
  fields, and `traceback` (the Lua stack where it was raised, `DebugHelpers.traceback`). Its `tostring` is
  `name: message`. The runtime's own errors (`ERR_TASK_CLOSED`, `ERR_TIMEOUT`, `MODULE_NOT_FOUND`, …) have the same
  shape. A `@Cloned` argument with a function in it fails with the code `ERR_DATA_CLONE`. An uncaught error prints its
  text and the script's part of the traceback (a task's body runs under `xpcall`, which keeps the traceback of a
  string error). The CraftOS APIs (20.3) hand CC programs plain strings instead, so `pcall` with `err:match` works
  as in CC.
- A handle's methods take `:` (`pipe:write(text)`; the bridge drops the handle when it comes first) and still `.`, as
  in CC (Q27). Modules take `.`.
- Lua counts from 1 (Q25, `LuaBridge.INDEX_BASE`): its native calls pass base 1 (`ValueArguments`), so the
  generator shifts `@Index` arguments and results; `LuaGuest.dispatchEvent` shifts the `@Index` arguments of native
  events (`IndexShift.event`), and an index's range error shows its bounds from 1 (`IndexShift.rangeError`:
  `bad argument #1 to 'select' (must be >= 1 and <= 16)`). The Lua ROM libraries shift the positions of their own
  (JS) counterparts themselves.
- `LuaValues` converts the value model. Lists are tables from 1: a table with only the keys `1..n`, or an empty one
  whose metatable has a true `__list`. A table whose keys are all strings is an object (`MapValue`); any other keeps
  its number and boolean keys, as in CC: Tweaked (`KeyedValue`, a `Map` in JS: `{ 1, 2, n = 2 }` arrives there as
  `Map { 1 => 1, 2 => 2, 'n' => 2 }`). Keys of other types are left out. Metamethods never run.
- Text crosses the neutral boundary as UTF-8 (design question Q11 of Phase 20):
  - Text from native code becomes a UTF-8 Lua string. A Lua string that is valid UTF-8 becomes text, any other
    string becomes bytes.
  - Where a native method takes bytes (`ByteBuffer`, `NamedMethod.bytes`), a Lua string is always passed as its
    bytes, even when it is valid UTF-8 (`hexEncode("é")` is `c3a9`). As text, native code would read it as Latin-1.
  - CC differs: there a Lua string is Latin-1 text, one character per byte, and the glyphs 128–255 are the
    terminal's own. The CraftOS layer restores that view where CC programs see it: `term`'s glyphs (20.5),
    the APIs and `string.len`-based code in 20.3. `runtime.lua` does not.
- A `.lua` always runs in our Lua, with or without a shebang; CraftOS is a program of its own (`craftos`,
  `craftos -s <script>`, or the first console's session, 20.8), run like an emulator. A script sees `lang/lua/runtime.lua`, the
  start of the JS module tree in Lua (20.L; the libraries come in L2–L6):
  - its arguments as `...` and `arg` (`arg[0]` is the program); a chunk that returns a table with `main` has
    `main(args, cwd)` called, as in JS;
  - `process` (`pid`, `ppid`, `argv`, `env`, `exitCode`, `cwd()`, `exit`, `kill`, `nextTick`, `on` / `off` for
    `'exit'` and signals; `stdin` / `stdout` / `stderr`, the streams of `tty`, made on first use), `print` and Lua's
    `io` (no `console`: it is JS's; timers are the module `timer`, there are no timer globals):
    - the standard streams are Lua files (L7 B2, `internal/stream.lua`): `io.stdin` / `io.stdout` / `io.stderr` are
      `process.stdin` / `stdout` / `stderr`; a reader has `read` (Lua's formats, `"l"` by default) and `lines`, a
      writer `write` (the stream, or `nil, err`: `EPIPE` once a pipe's reader is gone), `flush` and `setvbuf` (`"no"`
      by default); both have `close` and `seek` (`nil, ESPIPE`). A read, or a write to a full pipe, waits in the
      calling task (`tryRead`, then `notifyReadable` / `notifyDrain` and the bus events `pipe_readable` /
      `pipe_drain`), so the process's other tasks go on; outside a task it blocks the process. A TTY's input also
      gives `keydown` / `keyup` / `mouse` / `paste` events; while one has a listener the stream is in event mode (the
      pipe flows, `pipe_data`) and `read` raises `ERR_INVALID_STATE`. There are no `data` / `end` / `drain` events, no
      `pause` / `resume`, no write callbacks. The end of a pipe is sticky, a TTY's (Ctrl+D) is not. `term` and
      `readline` read raw keys through the stream's internal `_readRaw`;
    - `io.read` / `io.write` / `io.lines()` use the default files, switched with `io.input` / `io.output` (a file or
      a name); `io.close()` closes the default output; `io.type` knows both kinds of file;
    - `io.open` / `io.lines(name)` and `os.remove` / `os.rename` (L7 B1: files of the ROM library `internal/file` over
      `internal/fs`; a file holds its contents while it is open and writes them back on `flush`, `close` and through
      `internal/loop.atExit` when the process ends, after its 'exit' listeners, appending what was only added at the
      end; a writing mode checks at the open that the file can be written; failures give `nil, err` with `fs`'s error
      object);
    - `io.popen(cmd, "r" | "w")` and `os.execute(cmd)` (L7 B3, `internal/popen`): the command line runs through
      `bash -c` as a child (`child_process.spawn` / `spawnSync`); `os.execute` waits with the caller's streams (no
      command: true), `io.popen` gives the child's stdout or stdin as a B2 file whose `close` closes the pipe and waits
      (in the task, else blocking through `kernel.waitChild`). Results as Lua 5.2's: `true | nil, "exit" | "signal",
      code`; bash does not exec its command, so a signal that ended the command is bash's status 128 + its number;
  - `os`: `exit`, `getenv` (from `process.env`), `time` / `date` / `clock`, `remove` / `rename`, `execute`. Dates
    are in UTC (`LuaDates`): a computer has no time zone;
  - `internal/events` (`on`, `once`, `off`, `emit`; `listenAll` for CraftOS's event loop), `internal/loop`,
    `internal/process`, `internal/async`;
  - `async` (`/rom/lib/async.lua`), after Neovim's `vim.async`: `run([name,] fn, …)` makes a task (inside a task, a
    child), `await(task)`, `await(argc, fn, …)` (a callback inserted as argument `argc`, as in `vim.async`; later
    arguments move up), `await(fn, …)` (a callback last), `pawait`, `wrap`, `sleep(ms)`, `timeout(ms, task)`,
    `iter(tasks)`, `semaphore(n)`, `checkpoint()`, `isClosing()`; tasks have `onComplete`, `detach`, `close`,
    `completed`, `status`, `traceback`, `raiseOnError` and `name`. A child starts at its parent's next wait; the
    parent completes after its children; a child's failure nobody waits for fails the parent and closes the other
    children; a top-level task's failure nobody waits for is uncaught (exit code 1). `close` is cooperative: the
    task's wait raises `ERR_TASK_CLOSED` (and so does every later wait), the operation it waited for is closed
    first;
  - `require(name)` (a callable table with `paths`, `cache`, `resolve`, `uncached`): a module of the runtime, a
    native module, or a Lua file relative to the requiring chunk (`./x`), absolute, or on `require.paths`
    (`/rom/lib`), as `name.lua` or `name/init.lua`. The chunk gets `name, path` and returns the module. The
    libraries' sources are `projects/core/src/lua/rom/lib/`, copied to `/rom/lib` beside the JS ones;
  - the ROM libraries (20.L, L2) are the JS modules in Lua, same names and members (checked by `:docs:checkParity`):
    `path`, `env`, `os`, `system`, `fs` + `fs/async`, `events`, `timer` + `timer/async` (L7; `timers` in L2), `process` and `util`
    (L2), `tty` (L3b: the streams of `internal/stream.lua`, Lua files since L7 B2; positions from 1; one program
    per process, so no job control of listeners; CraftOS makes the streams before it removes the globals), `term` (L3c: `Term.new([tty])`, positions from 1, palette colours as `{ r, g, b, a? }` tables),
    `readline` (L3d: over the same `LineEditor`; positions from 1, `readline/async`'s `question` waits in the task;
    L7 M2: `readline.readline(prompt, options)` after lua-linenoise, a blocking read whose keys come straight from
    the input through a `Term` while the loop waits, `nil, err` with `EOF` / `ABORT`; the Interface's blocking
    `question` reads the same way; no callback forms; a non-terminal Interface reads its input's lines in a task of
    its own, a terminal one listens to its keys, and a paused one leaves the input),
    `child_process` (L3e: over `internal/kernel`; children in any language, no job control: one program per process;
    the pipes are Lua files, `"close"` follows `"exit"` and the output stays readable),
    `peripheral` (L4a: a wrapped device's methods take a colon, its positions count from 1, also through `call`;
    `peripheral/async`), `redstone` / `rs` and `screen` (L4b: bundled channels keyed by dye id, consoles from 1),
    `pocket`, `commands` (+ `commands/async`; L4c), `turtle`
    (L4d: slots from 1, `turtle/async`), `storage` (+ `storage/async`; L5a: the files are Java's `internal/storage`,
    shared with JS), `config` (L5b: the checks are Java's `internal/config`, a key's `validate` stays in the language;
    the files and `config_change` are shared with JS), `service` (+ `service/async`; L5c: a client of the JS manager in
    the root process, over the same kernel messages), and `json` (Lua only, lua-cjson's API over Java's `core/json`; JS has
    its built-in `JSON`). `console` is JS-specific (the user's decision): Lua prints with `print` / `io.write`. A JS
    module's
    `/promises` flavour is `/async` in Lua, whose functions wait in a task (`async.await`); Lua has no callback forms
    (Q6, L7): a module's function blocks, its `/async` twin waits in the calling task.
    `require("os")` is Node's `os`, the global `os` stays Lua's standard library. Their errors are the error objects
    above, with JS's codes and messages (`internal/errors`, `internal/validators`). File offsets count from 0 as in
    JS, character positions in strings from 1. Where JS returns an async iterator (`events.on`,
    `timer.async.every`) Lua has an iterator for a `for` loop that waits in its task, with `close()`
    (Lua 5.2 has no to-be-closed variables, so `break` does not close it). `events` is a table holding the class
    `EventEmitter` (`.new()`, methods with `:`) and the helpers, as the class's methods and the helpers would share
    a table. The global `process` and the timers live in `runtime.lua`; `require("process")` returns it. Lua has no timer
    globals (L7): `timer` (`internal/timer`, after luv's timers and hump.timer) gives a `Timer` handle from `after` /
    `every` / `immediate` (`cancel`, `reset`, `ref` / `unref`), `timer/async` waits. `util.inspect` writes values in
    Lua's syntax (`{ 1, 2 }`, `{ a = 1 }`, `<function>`, `<cycle>`; `internal/inspect.lua`, with inspect.lua's
    `newline`, `indent` and `process`); Lua formats text with `string.format`. `util` is the part of
    Node's that means something in Lua (Q21): no `promisify` (`async.await` waits for a callback function),
    `inherits`, `types`, `format`, `callbackify`, `deprecate` or `debuglog`; `parseArgs`' token indices count from 1;
    `defineCommand`'s logic (parser, help, completion, the checks of a definition) is Java's `internal/command`
    (`core/command`), which each language wraps: the wrapper sends the definition as data, keeps its functions
    (`validate`, `complete`; Java asks for a verdict or candidates by slot) and prints, exits and raises in its own
    words. Lua's wrapper is `internal/define_command.lua` (`util.defineCommand`; `command:parse()`, `args:get(name)`,
    lists from 1 in its messages): a Lua table has no order, so it asks Java to read the definition with `tables`
    (options and subcommands by name, an empty table where a list is expected is one). Bash completes a program
    from the ROM's manifest, a completions file (`/etc/completions/<name>.json`, written by the builtin
    `complete <program>`), a JavaScript program's module, or else by running the program in completion mode
    (`internal/shell/metadata.ts`: only a source that mentions `defineCommand`, `POLYGLOT_COMPLETE=candidates` or
    `definition`, killed after 2 s); `parse()` then prints the candidates or the entry (native `manifest`) and exits;
  - `string.rep` and `table.concat` refuse strings longer than `max_string_length`. Concatenation with `..` is
    not limited: Cobalt has no hook for it, so a doubling loop is stopped by the heap guard, not by the limit.
- CraftOS (20.2) is CC's Lua ROM, restored from the tag `lua-rom-last` into `projects/core/src/lua/craftos/` and
  copied as it is to `/rom/craftos` (`bios.lua`, `rom/`). The program `craftos` (TypeScript, `/rom/bin/craftos`)
  runs `/rom/craftos/boot.lua` as a Lua child in the foreground: the shell in the alternate screen, or with
  `-s script args…` one script in the shell's environment, its outcome the exit code. With the config key
  `console.shell` set to `craftos` (20.8), the JS OS starts `craftos --console` instead of bash as the first
  console's first session of a boot (`rom/os/index.ts`, `sessionFor`); once it ends (`exit`), bash takes over there
  until the next boot. There is no boot target `craftos`: CraftOS stays a process under the JS OS, and the
  firmware's targets (19.6) are the JS OS alone until mods bring other languages. `boot.lua` is the machine layer,
  what CC's Java side was:
  - `fs` over `internal/fs`: CC's paths (`rom/…` is `/rom/craftos/rom`, the rest the computer's), CC's error
    strings, handles over whole-file reads and writes;
  - CC's native `term` over the TTY (20.5): it keeps cursor, colours and palette itself (CC's native terminal
    cannot be read back, so there is no grid of our own), places the real cursor before each draw and clips as CC
    does (nothing outside the screen, the cursor still moves). Text goes out as the blit sequence, each byte as its
    glyph (128–255 as U+0080–U+00FF, which the TTY draws as glyphs, C1 controls included; glyph 27, ESC, appears
    as `?`, as it would end the sequence). `setPaletteColour` changes what the TTY shows (OSC 4, TTY index 15 - the
    blit digit); the colours shown before come back when CraftOS ends: from `finish`, its `process.on("exit")`
    listener (an error, a signal it does not catch) and, after SIGKILL, from the `craftos` program, which keeps the
    console's colours. With `-s` the script's row is unknown, so it moves relatively from the bottom row; into a
    pipe or a file only the text and its line breaks are written. `term.redirect` and `window` are CC's own, over
    it. A resize of CraftOS's TTY is CC's `term_resize` (the `tty_resize` of other TTYs is not CC's);
  - `os` (id, label, alarms, clock, time) over `internal/system`; `os.startTimer` is a timer of the process
    (`loop.schedule`), so the computer's own `timer` events (other processes') never reach CC code, whose ids
    would match CraftOS's; `shutdown` / `reboot` end the process (CC's bios shuts down when its shell exits, so
    that is `exit`), and `reboot` also reboots the computer when CraftOS is the console's session (below); `redstone` / `rs` as CC's (20.3 B: sides in any case with CC's
    `unknown option` error, analog values truncated and checked, bundled cables as bit masks over our tables keyed
    by dye, `testBundledInput`, the `redstone` event without arguments);
  - `peripheral` (20.3 C): the native layer CC's own `rom/apis/peripheral.lua` expects. A device is named as in CC:
    by its side, or reached through a network by its network name (our id; a side device's id, a UUID or a `/dev`
    path are not CC names). A wired modem is also a `peripheral_hub` with CC's remote methods; the registry does
    not say which modem reached a device, so each hub lists every device not on a side. A device of a type CC
    knows (drive, printer, speaker, computer / turtle, command, modem, monitor, redstone_relay, workbench,
    inventory, fluid_storage, energy_storage) has exactly CC's methods for it, in CC's shapes (the printer's
    positions as two values, a relay as CC's redstone); ours are not there (`No such method`). A device of no type
    CC knows shows its methods as another mod's peripheral would. With the crafting upgrade, a turtle has CC's
    `workbench` on the first of `left` / `right` that no module takes (#97 P3): a device of CraftOS's own whose
    `craft` crafts from the inventory as CC's did (the hidden native `internal/craftos_turtle`, in a grid of its own,
    so the turtle's crafting grid stays as it is). A monitor is drawn by a terminal of the same
    factory over its TTY (`getTty`), its palette given back as the console's. `peripheral`, `peripheral_detach`
    (the name it had when attached), `disk`, `disk_eject`, `speaker_audio_empty`, `modem_message`,
    `monitor_resize` and `monitor_touch` (the cell only) name the device as CC does;
  - the modem (20.7): CC's `rednet` and `gps` run over CC's modem methods as they are. CraftOS keeps the channels
    it opened apart from those other processes opened, as the JS OS keeps `internal/net`'s channel 65533 open on
    every modem: `isOpen` answers from its own, `modem_message` reaches CC only on them (and never as one of our
    datagrams, a table with `dgram = 1`), and `close` / `closeAll` close a channel on the modem only where CraftOS
    opened it there (never 65533; its channels close when it ends). The limit: CraftOS does not know which other
    process uses a channel, so when it opened one first and a program of another language opened it too, CraftOS's
    `close` closes it for that program as well. A message goes out as CC sends it, without its
    functions; its number and boolean keys stay as they are (as in every conversion of our Lua, see above). Channels are checked with CC's error (`Expected number in range 0-65535`). Our
    `rednet` and `gps` speak CC's wire format, so CraftOS computers and the OS's understand each other (see
    [Networking](#networking-m5-70));
  - `http` (20.3 D): the native layer CC's own `rom/apis/http/http.lua` expects, only when `internal/http` exists
    (HTTP turned on). `request`, `checkURL` and `websocket` answer `true`, or `false` and the reason (too many
    requests and disabled websockets raise, as in CC); the events are CC's, paired by URL (our request ids
    dropped). A response is CC's handle (our read handle, `getResponseCode` as code and message, the headers as a
    table with repeated ones joined by commas); a websocket's `receive(timeout)` waits for its URL's
    `websocket_message` in CraftOS's own event queue, as CC's does; without HTTP there is no `http` global, and
    CC's `wget` says so itself;
  - `commands` (20.3 E): the native layer under CC's `rom/apis/command/commands.lua`, on a command computer only.
    `exec` answers as CC's (success, the messages as lines, the affected count); a failed command or disabled
    command blocks are `false` and the messages, not errors. `execAsync` runs the command through `loop.call`
    without blocking CraftOS and queues CC's `task_complete`; `getBlockPosition` is three values, block infos keep
    CC's fields (`tags` as a set, `nbt`); ours (`getDimension`, `getEntities`) are not there. Our own
    `task_complete` events (our task ids) never reach CC code;
  - `turtle` (20.3, #97 P2b Q6): the native layer under CC's `rom/apis/turtle/turtle.lua`, on a turtle only. CC's old
    functions over ours: an action answers `true`, or `false` and CC's reason (our `ERR_TURTLE_` failures and the
    "nothing" results carry CC's texts); `dig` / `attack` take CC's side as the hand; `place` puts the selected item
    into the hand without a mining tool (as the ROM's `placeFrom`) and uses it sneaking, so that, as in CC, no block
    is used but CC's `turtle_can_use` ones (beehives, cauldrons, the composter); the fuel level is the energy over
    the energy a move costs (`"unlimited"` when moving costs nothing). `refuel` burns item after item from the
    selected slot in the burner and waits (the process's own `system.sleep`) until its energy is in or the turtle
    is full; a battery discharges there instead; the burner's leftovers (an empty bucket) come back into the slot;
    `refuel(0)` only checks. `equipLeft` / `equipRight` swap the selected slot with that hand, `getEquippedLeft` /
    `getEquippedRight` give its item (`false, "No hands"` without the hand upgrade). None of ours (modules, the
    burner, energy rates, facing, entities); `turtle_burner`, `turtle_burnt` and `turtle_tool_broken` are dropped.
    CC's 16 slots are a 4 × 4 laid by row and column onto the turtle's own square (#97 P3, Q11): on a normal
    turtle's 3 × 3, slots 4, 8, 12 and 13–16 are empty, have no room and can be selected (an empty selection of
    CraftOS's own, which drop, place, refuel, compare and equip treat as an empty slot); CC's crafting layout lands
    on the 3 × 3; a slot outside 1–16 is CC's `Slot number N out of range`;
  - modules (20.3 Q1, Q4): our modules are devices on no side, CC's upgrades are on sides. A turtle's first two
    modules that are devices appear as `left` and `right` (module slot order) and hide the blocks beside there; a
    pocket computer's module slot 1 is `back`. Further modules keep their ids; no module is in a hub's list. The
    sides are kept (`getModules` waits for the server) until a device comes or goes, or `equipBack` /
    `unequipBack` change them;
  - `pocket` (20.3 F): `equipBack` / `unequipBack` over module slot 1, answering as CC's (`"Cannot find player"`,
    `"Cannot find a valid upgrade"`, `"Nothing to unequip"`); none of ours, `pocket_action` and the `player_*`
    events are dropped;
  - the natives CraftOS hands to CC code (`ccFunction`, `ccResults`; the handles they return too) answer in CC's
    form: an error object becomes its message, raised at the caller (as Cobalt places a Java error), an argument
    error worded as CC's (`bad argument #1 (number expected, got string)`: no function name, a device method's own
    arguments counted), and "nothing to do" stays `value, reason`;
  - input: stdin flowing. Once raw, CraftOS asks the terminal for the kitty keyboard protocol and bracketed paste,
    so its keys become CC's `key` (repeats with `isHeld`), `key_up`, `char` and `paste` events, a modifier key alone
    too (edit's menu opens with Ctrl). On an advanced (colour) terminal it also asks for the mouse (presses, drags
    while a button is held and releases, in SGR's form, `CSI ? 1002 h` and `1006 h`): CC's `mouse_click`,
    `mouse_drag`, `mouse_up` and `mouse_scroll`, the cell from 1, without the modifiers. Ctrl+C and Ctrl+T held for
    a second are `terminate`;
    Ctrl+R / Ctrl+S held reboot or shut down the computer, in the client. Plain bytes (a pipe, typed text) are
    decoded as a terminal sends them. The TTY turns raw only once CraftOS waits for an event, so Ctrl+C still
    sends SIGINT to a busy script; killed, `craftos` gives the keyboard protocol back. The bios runs as a coroutine
    that gets the events it waits for, as on a CC computer. CC's event queue is `boot.lua`'s own, over the loop:
    every native event (`internal/events.listenAll`), CC's timers (ref'd timers of `internal/loop`) and
    `os.queueEvent`, in the order the loop delivers them; the main task waits for the next one with a handle open;
  - the process's working directory as `shell.dir()` for `-s`;
  - native modules for CC's `require`: `boot.lua` puts them into the registry's `_LOADED`, which `cc.require` copies
    into every program's `package.loaded`, so `require("internal/fs")` works without a change to CC's files.

  It invents no rights: everything CC did natively goes through a native module, so the checks in Java apply to
  the process. Changes to CC's files are marked `CC: Polyglot` (the `-s` hand-over in `bios.lua` and
  `programs/shell.lua`).
- `:core` only compiles against Cobalt. The mod jars carry its jar as a resource, and `IsolatedLoader` loads it
  together with `lang.lua` (without `LuaProvider`) in a class loader of its own, as GraalJS (see
  [Architecture](architecture.md#layers-of-the-runtime)).

Tests: `lang/lua/LuaValuesTest`, `core/computer/StdioLuaTest` (Lua programs from the real bash),
`core/computer/StdioLuaLibraryTest` (the ROM libraries, programs in `src/test/lua/stdio/`, the twins of
`src/test/ts/stdio/`),
`core/computer/StdioCraftOSTest` (a CC script with `craftos -s`, the CraftOS shell), the gametests `Craftos_Test`
(typical CC scripts in a world: redstone with `parallel`, a wired network, the exit code, CC's turtle API,
`refuel`, modules as sides, CC's pocket API, CC's turtle programs, gps and rednet between CraftOS computers and with the OS),
`Monitor_Test.Craftos_monitor`,
`Inventory_Test.Craftos_details`, `Devices_Test.Craftos_commands`,
`lang/js/GraalJSProcessTest` (the watchdog and SIGKILL on a Lua process), and the conformance suite
(`lang/lua/LuaConformance`, see [Testing](testing.md#conformance-suite)).
