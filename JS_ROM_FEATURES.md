# JS ROM Features — Design Spec

> **Audience**: implementers of CC: Polyglot's ROM (`projects/core/src/ts/`).
> **Purpose**: what the ROM provides — boot, libraries and programs — implemented and planned.
> **API details** of modules live in [JS_API_REDESIGN.md](JS_API_REDESIGN.md); milestones, order and acceptance
> criteria in [doc/history/JS_MIGRATION_HISTORY.md](doc/history/JS_MIGRATION_HISTORY.md) → Phase 17.

Principles (decided 2026-12-05): **standard first** (ECMAScript / web platform, then Node, then an own design),
breaking changes are fine and there are no Lua formats, **Linux-like** (services instead of startup scripts, config
in `/etc`, logs in `/var/log`, `man`, `--help`). The compatibility layer (#33) is for Java mods only.

---

## Layout

| Path | Contents |
|---|---|
| `rom/os/init.ts` | the JS OS's init (pid 0, started by the Java firmware): the Node globals, `require.paths`, the banner, then `/rom/os/index.ts` or the chosen boot entry |
| `rom/os/index.ts` | the OS: devices, `/mnt`, `PATH`, services, consoles (getty-like) |
| `rom/os/bin/` | system programs (coreutils-like) |
| `rom/bin/` | bash and the editors |
| `rom/bin/turtle`, `rom/bin/pocket`, `rom/bin/command` | device programs, on `PATH` only on that device (planned) |
| `rom/games/` | games, on `PATH` |
| `rom/lib/` | libraries; ROM core modules resolve before `require.paths` and with `node:` (`JSRequire.ROM_CORE_MODULES`); only code here can require the native `internal/*` modules (#78): `internal/codec`, `internal/http` & co. are not reachable from programs, which use `TextEncoder` / `atob` / `fetch` / `WebSocket` / `audio/dfpwm` |
| `rom/services/` | system service units (read by init; none shipped yet) |
| `rom/man/` | man pages, on `MANPATH`: `<program>.md` (section 1, after the generated help), `lib/<module>.md` (section 3) |
| `rom/motd.txt` | the tips |
| `rom/commands.json` | the programs' command metadata, generated at build time (`compile-ts.mjs`, `ccPolyglot.commandManifest`) |
| `types/` | hand-written `.d.ts` for ROM modules; native modules' types are generated |

## Boot

1. **firmware** (Java, `core.computer.Firmware`, 19.6): picks the boot target (`os` in `computers.json`, else
   `default_os`), shows the boot menu when the computer or a disk has a `/boot.js` (or another language's `/boot.*`),
   and starts pid 0 with the chosen init.
2. **init** (`rom/os/init.ts`): installs `process`, `console`, the timer functions and `queueMicrotask`, sets
   `require.paths` (`/rom/lib`), prints the banner and imports `/rom/os/index.ts` (or runs the boot entry).
3. **OS** (`rom/os/index.ts`): detects the device type, creates `/mnt` and mounts disks there, sets `PATH`
   (`[/rom/bin/<device>:]/rom/os/bin:/rom/bin:/rom/games`), runs a shell on every console that is shown and not used (`console_show` /
   `tty_released`; the first console always gets one).
4. Before the first shell, the OS starts the enabled services (`/rom/services`, `/etc/services`) in dependency order
   (#68); a unit that fails is reported and never holds up the boot. `motd` is shown by the console login (M7).
   There are **no startup scripts** (`/startup`, `startup.lua`, disk startup): a program that should run at boot is
   a service (`systemctl enable <program>`).

## Lua ROM → CC: Polyglot

| CC: Tweaked | CC: Polyglot | Status |
|---|---|---|
| `print`, `write`, `read`, `printError`, `io` | `console`, `process.stdout/stdin`, `readline`, `fs` | done (#34) |
| `os` | `system` (incl. the event bus: `system.on`), timers, `process`, Node's `os` | done |
| `fs` (paths) | `fs` (Node), `path` | done |
| `term`, `window`, `multishell` | TTYs, `Term`, virtual TTYs (`internal/pty`), virtual consoles + `chvt` | done (#50) |
| `colors`/`colours` | `color` (`Color`, `Dye`), colour indices `ColorIndex` | done (#2, #54) |
| `keys` | `Key` (`term`, `tty`), `'keydown'` / `'keyup'` | done (#2) |
| `vector` | `geometry` (`Point`, `Vector`) | done (#2) |
| `textutils` | `JSON`, `util.inspect`, `Term.tabulate` / `page`, `system.gameDate()` (#63), `encodeURIComponent` | done (#3) |
| `paintutils`, `cc.image.nft` | `image` | done (#3) |
| `cc.pretty` | `util.inspect` | done |
| `cc.expect` | `internal/validators` (Node `ERR_*` errors) | done |
| `cc.strings` | `String.prototype.*`, `Term.print` wraps | not needed |
| `cc.require`, `cc.internal.*` | `require`, engine | not needed |
| `peripheral`, `redstone`, `turtle`, `pocket`, `commands`, `http` | ROM wrappers over `internal/*` (#62); `http` stays internal | done |
| `parallel` | promises, child processes | not needed |
| `disk` | drive device (`peripheral.wrap('/dev/drive0')`), `mount`, `drive`, `eject` | partly; `eject` M6 |
| `http` wrappers | `fetch`, `WebSocket` (web standard) | M2 |
| `cc.base64` | `atob`/`btoa`, `Uint8Array.fromBase64` / `toBase64` (ES2026) | M2 |
| startup, autorun | services (`systemctl`) | M3 |
| `settings`, `set` | `config` module + `config` program | M4 |
| `rednet`, `gps` | `dgram`, `dns`, `rednet` helper, `gps` | M5 |
| `cc.completion`, `cc.shell.completion`, `shell.setCompletionFunction` | `export const command = util.defineCommand({…})` (completion handlers) | done (M7) |
| `help` | `man`, `help` | done (M7) |
| `cc.audio.dfpwm`, `speaker` | `Audio` (HTML), `audio`, `audio/dfpwm` | M9 |
| `apis`, `pastebin`, `adventure`, `redirection`, `lua`, `import` (Lua) | — | dropped |

## Program conventions

- A program is a module in a `PATH` directory. It exports `main(args, cwd)` (may be `async`) or runs its top-level
  code; exit code = `process.exitCode` (0 ok, 1 error, 2 usage). Errors go to stderr as `<prog>: <message>`.
- Event-driven programs (listeners, timers) end when nothing ref'd is left or on `process.exit()`.
- Programs that export `main` export `command = util.defineCommand({ name, description, options, positionals,
  subcommands, examples })` and parse with `command.parse(argv)`: typed arguments, `-h`/`--help`, usage errors
  (`prog: message`, the usage, exit code 2), bash completion (built-in kinds `file`, `directory`, `program`,
  `device`, or a function) and the man page. Every ROM program has one (see AGENTS.md, "Writing a program").
- Reads stdin when no file argument is given (filters: `cat`, `grep`, `head`, …).

---

## Libraries

### Implemented

| Module | Contents |
|---|---|
| `process`, `console`, `util`, `readline` (+`/promises`) | Node-style stdio (#34), see JS_API_REDESIGN.md |
| `timers` (+`/promises`) | Node timers over ticks (#45) |
| `tty` | `ReadStream` / `WriteStream` over native TTYs, `TTY`, `CSI`, `decodeInput`, `Key`, keyboard protocols; `openFramebuffer()`: a screen's, pocket computer's or monitor's display as a pixel framebuffer (6 × 9 pixels per cell, palette indices), without the TTY (#91) |
| `term` | `Term`: drawing over ANSI, colours and palette, reading keys / input / lines, `tabulate`, `page` |
| `child_process` | `spawn` / `spawnSync` / `exec` / `execSync`; `run` (wait for a program, its exit code; was `os.run`) |
| `os`, `events`, `path` | Node's modules (`hostname`, `uptime`, `EOL`, …; `EventEmitter`, `once`, `on`; POSIX paths) |
| `system` (+`/promises`) | computer, in-game time (`gameDate()`), timers, process table, `Signal` (#60) |
| `peripheral` (+`/promises`) | devices by id or `/dev` path, `wrap`, `find`, attach / detach (#61) |
| `color`, `geometry`, `image`, `env`, `resolve` | colours, points / vectors, nfp / nft images, environment variables, path resolution |
| `storage` (+`/promises`) | program state that survives restarts (#95): `open(name)` → JSON value replaced atomically (`get` falls back to a replacement a restart left), `journal(name, { limit })` → append-only lines cut back atomically once 25 % over the limit, `lock(name, fn)` (lock file with pid + start time); relative names under `/var/lib`. Used by `config`, the bash / js histories, `stripmine` |
| `canvas` | `Canvas`: pixel graphics on a display's framebuffer (#90, #91): pixels, lines, rects, circles, flood fill, text in the terminal font, images with dithering, `getPixels` / `putPixels`, adaptive palette; `render()` sends the changed rectangle; displays only (`ENODEV` elsewhere); `on('mouse')`: clicks, drags and the wheel in canvas pixels (raw mode + SGR-Pixels while listened to), `on('mousemove')`: moves without a button (mode 1003 while listened to); the `clock` game uses it |
| internal | `internal/tty` (jobs), `internal/devices` (`/dev` names), `internal/errors`, `internal/validators`, `internal/vi/*`, … |

### Planned

Specified in JS_API_REDESIGN.md → "Planned: ROM completion (Phase 17)":

| Module / global | Milestone |
|---|---|
| `TextEncoder`/`TextDecoder`, `atob`/`btoa`, `Uint8Array` base64/hex, `URL`/`URLSearchParams`, `AbortController`/`AbortSignal`, `Event`/`EventTarget`/`DOMException`, `structuredClone`, `fetch`/`Request`/`Response`/`Headers`, `WebSocket` | M2 |
| `service` (+ catchable signals in `process`) | M3 |
| `config` | M4 |
| `dgram`, `dns`, `rednet`, `gps` | M5 |
| `util.parseArgs`, completion helpers (`internal/completion`) | M7 |
| `Audio`, `audio`, `audio/dfpwm` | M9 |

---

## Programs

### Implemented

| Program | Summary |
|---|---|
| `bash` | interactive shell on `readline`: history, Tab completion, `$VAR`, builtins `cd exit export unset` (and those of M7), programs as jobs |
| `edit` | simple full-screen editor (like nano), event driven, syntax colors as in `vi` |
| `vi` / `vim` | modal editor (#10), see below |
| `js` | JavaScript REPL, see below |
| `about`, `id`, `label`, `time`, `reboot`, `shutdown` | computer info and control |
| `ls`, `cat`, `cp`, `mv`, `rm`, `mkdir`, `echo`, `clear` | files and output (`type` is a bash builtin) |
| `touch`, `less`, `more`, `head`, `tail`, `wc`, `grep`, `sort`, `uniq`, `tee` | Linux basics: files and filters (M8) |
| `df`, `du`, `find`, `which`, `sleep`, `date`, `env` | Linux basics: disks, search, time, environment (M8) |
| `drive`, `mount` | where a path lives; disk mount points under `/mnt` |
| `peripherals`, `monitor`, `redstone` | devices: list, run a program on a monitor / text scale, redstone signals |
| `ps`, `kill`, `chvt`, `programs` | processes, virtual consoles, programs on `PATH` |

#### vi

`/rom/bin/vi.ts` (and `vim.ts`), the editor in `/rom/lib/internal/vi/` (no terminal in it; tested by `stdio/vi.ts`).
Event driven: stdin `'keydown'` / `'paste'` / `'mouse'` and stdout `'resize'`; the alternate screen, raw mode,
bracketed paste and mouse reports while it runs. Quitting is `process.exit()`: the job's end restores the TTY.

- `vi [file]`; the file's final line break is no line of its own and is written back.
- Modes: Normal, Insert (`i a I A o O`, counts repeat the typed text), Replace (`R`), Visual (`v V Ctrl+V`, `gv`),
  command line (`:`, `/`, `?`). The bottom row shows the mode, messages (errors in red), pending keys, `[+]`,
  `line,col`.
- Motions with counts: `h j k l` / arrows, `w W b B e E ge gE` (Ctrl+Left / Right), `0 ^ $ g_`, `gg G`, `{ }`,
  `f F t T ; ,`, `%`, `H M L`, `+ - Enter`, pages (`Ctrl+F B D U E Y`).
- Operators `d c y > < g~ gu gU` with motions, doubled for lines, or text objects (`iw aw iW aW i" a" i' a' i( a(
  i[ a[ i{ a{ i< a< ip ap`); `x X s S D C Y p P J gJ ~ r`; registers `"`, `"0`, `"1`–`"9`, `"-`, `"a`–`"z`
  (`"A`–`"Z` append), `"_`; `.` repeats the last change; `u` / `Ctrl+R`.
- Visual mode: motions, searches and text objects extend the selection; `o O`; `d x X D y Y c s C S R > < ~ u U J
  gJ r p P`, `:` with `'<,'>`; in a block `I` / `A` / `c` type into every line, a yanked block is put as a block.
- Search: `/ ? n N * #` (JavaScript regular expressions plus `\<` `\>`), wrapping around.
- Ex: ranges (`n . $ '< '> %`, `+n` / `-n`), `:w :q :q! :wq :x ZZ ZQ`, `:e[!]`, `:s/pat/rep/[giI]` (`&`, `\1`,
  `\r`, `:s`, `:&&`), `:d :y :> :< :j :m :t :co`, `:noh`, `:set number relativenumber ignorecase smartcase hlsearch
  wrapscan shiftwidth`.
- Insert mode: `Ctrl+W`, `Ctrl+U`, `Ctrl+Left / Right`. Mouse (`mouse=a`): click, drag, double / triple click,
  wheel; Shift+middle pastes.
- Syntax highlighting (#10) on color screens: JavaScript, TypeScript, JSON, shell, Markdown, by extension or `#!`
  line (`:set filetype=`, `:syntax on|off`). The tokenizer `/rom/lib/internal/syntax/` works line by line
  with a state carried to the next line, re-scanning only changed lines; fixed colors (comments gray, strings red,
  constants magenta, keywords yellow, types green, regexes orange, the rest cyan). `edit` uses it too.
- Completion (#10) in Insert mode: Ctrl+N / Ctrl+P (words of the text, nearest first; module names inside
  `require('…')` / `import … from '…'`), Ctrl+X Ctrl+F (file names); a menu, Ctrl+Y / Ctrl+E.
- Marks `m{a-z}`, `'` / `` ` `` motions, `''`, `:marks`, `'a` in ranges; macros `q{reg}` / `@{reg}` / `@@` / `@:`
  (keys as text in the register); a search as an operator's motion (`d/pattern`, `c?pattern`, `dn`).
- **Not supported:** `:!`, windows / buffers, file marks, the `js` REPL's input colored by the tokenizer (later).

#### js

Interactive JavaScript REPL like `node` without arguments (`/rom/os/bin/js.ts`, evaluator `rom/lib/internal/repl.ts`;
#3, #42). Prompt `> `, `... ` for unfinished input (open brackets, strings, templates, comments). Every input runs
as the body of a `new Function` inside `with (scope)` (an async function when it has a top-level `await` or an
`import` declaration), so any statement may block; top-level declarations are rewritten into the REPL's own scope
(`let` / `const` → `var`, `function f` → `f = function f` hoisted to the start), and globals an undeclared assignment
creates during the input are moved there. `import` declarations bind their names from `await import(…)`. The value of
the last statement (if an expression) is shown via `util.inspect` (coloured) and kept in `_`, the last error in
`_error`; a promise result is waited for and its value shown. `require` and `import` resolve `./` against the
working directory. Tab completes names, properties and module names in `require('`. `.help`, `.break`, `.clear`
(fresh scope), `.load <file>`, `.save <file>`, `.exit`; history in `~/.js_history`. Ctrl+C clears the line (twice on
an empty line exits) or stops waiting for an input's promise; programs the input started are ended (SIGINT, then
SIGKILL) and the lines typed meanwhile dropped. A blocking call is not interrupted: Ctrl+C reaches the REPL once it
returned. Ctrl+D or the end of piped input exits after the running input. An error thrown later by a callback an
input left behind ends `js`; a loop that never ends ends `js` after a few seconds ("Too long without yielding").
Limits: input is not compiled by Babel (it runs as GraalJS parses it); `const` can be reassigned. No `.editor`, no
`node` alias (users can add one in `bash.aliases`; `node file.js` would not work anyway).

#### mount, monitor

- `mount` lists drives with a data disk (`<drive id> on /<path> (<label>)`); `mount <drive> <path>` moves a drive's
  mount point (`drive.setMountPath`), `mount <drive> --default` resets it. A drive is an id, a `/dev` path or a side.
- `monitor <name> <program> [args…]` runs a program with the monitor's TTY as stdio; `monitor scale <name> <scale>`
  (0.5–5). Touches arrive as mouse input once the program enabled it (a press and a release; in pixels with
  `CSI.mouse(true, { pixels: true })`). The `monitor_touch` event carries the cell and the pixel (`pixelX`, `pixelY`).

### Planned (Phase 17)

Acceptance criteria per milestone are in doc/history/JS_MIGRATION_HISTORY.md; every program follows the program conventions above.

#### M3 — services (done, #68)

- **`systemctl`** `start | stop | restart | reload | status | enable | disable | list | logs [-f] [name]`;
  `enable <program> [--restart=no|on-failure|always] [--after=unit] [-- args…]` creates `/etc/services/<name>.json`
  when the name is a program path instead of a unit. `status` shows state, pid, uptime, restarts and the last log
  lines. Also `--name=<unit>` and `--now` (enable and start / disable and stop); `logs -n <lines>`.
- **`ps`** shows PGID, STAT (`R` / `T` stopped, `s` session leader), `?` as the TTY of a service or detached program,
  and the service's name; **`kill`** takes every signal (`-STOP`, `-CONT`, `-HUP`, …) and process groups
  (`kill -- -<pgid>`).
- **bash**: Ctrl+Z stops the foreground command (`[1]+  Stopped …`), `fg` continues it; programs ended by Ctrl+C are
  not reported.

#### M4 — configuration

- **`config`** `get <key> | set <key> <value> | unset <key> | list [prefix]`; keys `<module>.<name>`, values parsed
  by the schema's type; unknown keys are an error unless `--force`.

#### M5 — networking

- **`gps`** `locate [-t seconds]` (prints `x y z`), `host [x y z]` (stores `gps.position`, enables and starts the
  `gps-host` service; without coordinates it locates itself first), `unhost`. Implemented.
- **`wget`** `<url> [file]` (`-O file`, `-q`; the name from the URL otherwise), `wget run <url> [args…]`.
- **`curl`** `<url>` with `-X method`, `-H header`, `-d data`, `-o file`, `-i` (headers), `-L`, `-s`; prints the body.
- **`chat`** `host <name>` / `join <name> <nick>`: split screen (history above, input below), `/me /nick /users
  /help /quit`, keep-alive.
- **`rednet-repeat`**: a service unit (no program in `bin`) relaying `dgram` / `rednet` traffic between modems.
- `hostname [name]` (`/etc/hostname`), `ping [-c count] [-W seconds] <host|id>` (echo on port 7; exit 1 without a reply).
  Implemented. `wget`, `curl`, `chat` implemented as specified above (`curl -f` exits 22 on an HTTP error; `chat` is
  built on `rednet`: the host's `Room` relays, clients ping every 10 s and are dropped after 30 s; `/me /nick /users /help /quit`).
  Since 20.7 `chat` speaks CC: Tweaked's chat messages (`login` / `chat` / `logout`, `text` / `kick`, pings both ways,
  a random `nUserID` per user; commands are texts the host answers, as in CC), so CraftOS's `chat` and ours share rooms.

#### M6 — devices (implemented)

Programs of one kind of device live in `/rom/bin/<device>` and are on `PATH` only there (`rom/os/index.ts`: turtles
`/rom/bin/turtle`, command computers `/rom/bin/command`); run by path elsewhere they refuse with
`<prog>: requires a turtle` (or `a command computer`), exit code 1. `--help` / `-h` as the first argument prints the usage (M7 replaces
that with `usage` metadata); a wrong command line is exit code 2. Shared code: `/rom/lib/internal/program.ts`
(`fail`, `usageError`, `requireTurtle`, …), `internal/turtle_work.ts` (fuel from the inventory, `move` / `clear`
that dig and fight, `Stop`), `internal/equip.ts`.

- **`equip`** `[slot] [left|right|back]` / **`unequip`** `[left|right|back]` (`/rom/bin`, turtles and pocket
  computers): turtle: `equip` takes the item in `slot` (default: the selected one) and uses the free side, or asks
  `left|right` when both are free or taken; `unequip` takes the upgrade off the side that has one (asks when both
  do) into a free slot. Pocket computer: `equip` takes the first other upgrade from the player's inventory
  (`equipBack`), `unequip` removes it; no slot, only `back`.
- Turtle (`/rom/bin/turtle`):
  - `go <dir> [n] …`: `forward back up down left right` (short `f b u d l r`); `left` / `right` turn on the spot.
    A blocked move stops with `go: forward: Movement obstructed (0 of 5 done)`.
  - `turn <left|right> [n]`.
  - `refuel [count|all] [--until <level>]`: one item from the selected slot by default, lit in the burner and waited
    for (#118; an energy item discharges in the burner); `all` and `--until` use every slot (`--until` burns only what
    the level needs). `-n` / `--no-wait` lights one item and returns, `--status` shows the burner. Prints the level; `Turtle does not need fuel` when the
    config disables fuel. `-t` / `--tank` burns fluid (lava) from the equipped tanks instead (a count is in mB;
    `refuel: the tanks are empty`, `refuel: <fluid> is not a fuel`, `refuel: no tank equipped`; #81). Equipped batteries are
    part of the turtle's energy (#133), no source of refuel's.
  - `tunnel <length> [-t|--torches]`: 1 wide, 2 high, burns fuel items when low; a torch every 6 blocks behind the
    turtle with `-t`. Stops with `tunnel: reached bedrock | inventory full | out of fuel after N of L blocks`
    (exit code 1); "inventory full" means no empty slot is left.
  - `excavate <diameter> [--depth <layers>]`: a square pit (the turtle's column and the ones ahead and to the
    right), layer by layer from the one below the turtle down to bedrock. Empties the inventory into the chest
    behind the start when no slot is free and at the end, burns fuel items, keeps the fuel for the way home and goes
    home when it is done, at bedrock (a normal end), on low fuel or when the chest is full (exit code 1).
  - `stripmine [--length n] [--tunnels n | --no-end] [--spacing dx] [--rise dy] [--height h] [--width n] [--down]
    [--left] [--ore tag]… [--junk tag]… [--no-veins] [--no-autostart]`, `stripmine --resume | --reset`: 1×1 tunnels
    ahead from a face, column c at `c × spacing` to the side and `(c × rise) mod height` up (default 2 / 2 / 4: the
    crosses the turtle sees do not overlap and every unseen block has seen neighbours on all four sides; 1 / 2 / 5 sees
    everything); `width` tunnels make a band, the next band lies `height` above (`--down`: below) and is worked back
    towards the start. At every tunnel block it inspects up, down, left and right; ores (block tags / ids, default
    `c:ores`) are mined and their veins followed. Junk (item tags / ids) is dropped at once, one stack of a non-falling
    junk block is kept to seal water and lava beside the tunnel; lava sources become fuel with an empty bucket. It
    goes to the chest behind the start only when it comes out of a tunnel nearly full (or has no room in one), at
    the end, on low fuel or bedrock. Restart-proof: the state is saved in `/var/lib/stripmine` after every move (moves
    journaled and checked against the fuel, or GPS without fuel use; the heading kept by the job, turns journaled too, a turn cut short by a restart resolved by detecting the four sides against the known dug blocks, else `--resume --facing-ahead`), and a service unit
    `stripmine` (registered through `service`, disabled when the job ends or stops) resumes it at boot on the first
    console (`--console 1`). Ctrl+C stops it until `--resume`.
  - Shulker boxes in `excavate` and `stripmine` (#86, `internal/turtle_stash`): a box equipped on the side without the
    pickaxe, or carried, takes what is dug after every dig (onto same-kind stacks first); a full box is swapped for the
    next carried one on the same side (partly filled before empty), and the turtle walks to the chest only once no box
    has room. Kept back: buckets, the sealing stack, the boxes; found fuel is burnt for the way home plus the next
    layer / tunnel, the rest goes into the box and is taken out again on low fuel. At the chest the inventory and then
    every box are emptied (the boxes stay). Without a free side (a modem or compass beside the pickaxe) the pickaxe comes
    off for a moment once the inventory is (nearly) full, a box takes its place and is filled; a swap cut short by a
    restart is undone when the job starts. No option; the man pages describe it.
  - `craft [count]` (default 64; needs a crafting table upgrade), `dance`.
- **`eject`** `[drive]` (the only drive, or the only one with a disk), **`umount`** `<drive|path>` (removes the mount
  with the new `drive.unmount()`; the disk stays inserted and is mounted again at the next disk change).
- Command computers (`/rom/bin/command`): **`commands`** `[filter | path…]`, **`exec`** `<command…>` (prints the
  output, exit code 1 when the command failed).
- Energy helpers in `turtle` (and `turtle/promises`): `absorbUntil(side, amount)` (an integer 0 … 2³¹−1), `transferUntil`, `chargeToFull(side)`,
  `drainEmpty(side)`: loop the one-shot transfers until the amount moved or a transfer moves nothing (never hangs).

#### M7 — shell and help

- bash: pipes `a | b`, redirects `> >> < 2> 2>&1`, `&&` / `||` / `;`, quoting as in POSIX sh (single, double,
  backslash), globbing `* ? [..]`; builtins `alias` / `unalias` (persisted as `bash.aliases`), `pwd`, `history`,
  `source`, `type`, `help`; completion from program metadata.
- Job control (#59): `cmd &`, Ctrl+Z (stop), `jobs`, `fg [%n]`, `bg [%n]`, `wait`; `process.on('SIGTSTP' |
  'SIGCONT')`.
- **`man`** `[-s 1|3] <name>` (paged; pages from the directories on `MANPATH`, `/rom/man`. Section 1: program
  metadata + `<dir>/<name>.md`; section 3: modules, `<dir>/lib/<name>.md`; `man -k <word>` searches the same pages), **`help`** (the builtins; `help <builtin>`, else `man`).
  Done (M7).
- **`motd`**: `/etc/motd` (or a random tip from the ROM) shown when a console's shell starts (`motd.enabled`).
- **`import`**: waits for files dropped onto the computer (`file_transfer`) and saves them in the working directory.

#### M8 — Linux basics

Done (#73). Filters read stdin without a file (or `-`) and pass it on as it arrives; errors are `prog: message`.

- `touch [-c]` (an existing file is rewritten: there is no `utimes`).
- `less [-N] [-F]` (the `man` pager: `/pattern`, `n`, `N`), `more` (`--More--` in the shell's screen).
- `head` / `tail` (`-n`, `-c`, `-q`, `-v`, `-5`; `head -n -N`, `tail -n +N`; `tail -f` / `-F` / `-s` polls the files and
  reports truncation).
- `wc` (`-l -w -m -c -L`), `sort` (`-r -n -u -f -b -k -t -s -c -o`), `uniq` (`-c -d -u -i -f -s`), `tee` (`-a -i`).
- `grep` (JS regex; `-e -i -v -w -x -F -E -n -H -h -o -c -l -L -m -q -s -r -R -A -B -C`).
- `df [-h]` (the computer's drive, ROM and disks), `du` (`-a -s -d -c -h -b -x`; space as the drives count it).
- `find` (`-name -iname -path -type -empty -size -newer -maxdepth -mindepth -print -delete -exec -prune`, `( ) ! -a -o`).
- `which [-a]` (aliases, builtins, `PATH`), `sleep` (seconds, fractions, `s m h d`, `inf`).
- `date [+format]` (real time; `-g` in-game; `-u -d -r -I -R`), `env [NAME=value…] [program args…]` (variables are
  shared by a computer, so there is no `-i` / `-u`).

#### M9 — audio

- **`speaker`** `play <file|url> [--speaker id] [--volume v]`, `note <instrument> [pitch]`, `sound <name>`, `stop`;
  DFPWM and PCM WAV (8/16-bit, mono, 48 kHz); other formats are rejected by their magic bytes with a hint to convert.
  Implemented as `Audio` over all speakers (or `--speaker` ones), ended by Ctrl+C. `speaker list` lists the speakers.
- **`dj`** `play [drive]`, `stop [drive]`: music discs in disk drives (no drive named: the only one with a disc / every drive).

#### M10 — games (`/rom/games`)

`hello`, `paint` (`.nfp`, mouse, palette, save), `worm` (snake), `falling` (falling-block puzzle). Original
implementations in the spirit of CC's programs, colour terminals; they adapt to the terminal size.
Implemented: rules are pure modules in `rom/lib/internal/games/` (`worm`, `falling`, `paint`; `canvas` = row-diffing blit
buffer, `app` = argument check, alternate screen, quit/direction keys); the programs in `rom/games/` are event driven
(stdin `'keydown'` / `'mouse'`, stdout `'resize'`, a 50 ms `setInterval`). Keys: `q` / Ctrl+C quit (`paint` warns about
unsaved changes on `q`), `p` pauses, arrows / WASD / hjkl move. `paint [file.nfp]`: mouse left draws, right erases,
palette click; `p l b r g e` tools, `0-9` `[` `]` colours, `u` / Ctrl+Y undo / redo, `s` save, `o` open, `v` pen down.

---

## Config keys

Defined with `config.define` in the module that uses them (`config` program: `config list`). Done: `bash.*`, `motd.enabled` (`rom/lib/internal/shell/settings.ts`), `edit.tabSize`, `net.*`, `gps.*`.

| Key | Type | Default | Used by |
|---|---|---|---|
| `bash.aliases` | `Record<string, string>` | `{ dir: 'ls', copy: 'cp', move: 'mv', delete: 'rm', rs: 'redstone' }` | bash |
| `bash.autocompleteHidden` | boolean | false | bash completion |
| `motd.enabled` | boolean | true | console login |
| `net.modems` | `'all' \| string[]` | `'all'` | `dgram` (device ids of the modems to use) |
| `net.timeout` | number (s) | 1 | `dns` lookups, `rednet.lookup` |
| `gps.timeout` | number (s) | 2 | `gps.locate` |
| `gps.position` | `number[]` | `[]` | `gps-host`: the modem's `[x, y, z]` |
| `edit.tabSize` | number | 4 | `edit` |

## Events used by the ROM

Native events are `@Event` records (`EventMap`); keys, mouse and paste are internal and reach programs through their
TTY. Notable ones: `timer`, `alarm`, `terminate` (Ctrl+C on a TTY, with its id), `tty_resize`, `console_show`,
`tty_released`, `process_start` / `process_end`, `peripheral` / `peripheral_detach` (device ids), `disk` /
`disk_eject`, `monitor_touch`, `modem_message`, `http_*` / `websocket_*`, `speaker_audio_empty`, `file_transfer`,
`redstone`, `turtle_inventory`, `task_complete`, `unhandled_rejection`. `config_change` (the `config` module, a custom event on the bus). Planned:
`service_state`.

## Coordinates

Script APIs use **0-indexed** `{ x, y }` (`Term` cursor, decoded mouse events, the printer). ANSI on the wire is
1-indexed; `tty.CSI` and `tty.decodeInput` convert. Mouse events are in cells, or in pixels of the display (6 × 9 per
cell, `event.pixels`) once a program asked for xterm's SGR-Pixels (`CSI.mouse(true, { pixels: true })`, mode 1016);
`canvas.on('mouse')` always reports canvas pixels. Moves without a button (`action: 'move'`) only after
`CSI.mouse(true, { move: true })` (any-event tracking, mode 1003; at most once a tick, not on monitors) or through
`canvas.on('mousemove')`.

## Concurrency

| CC concept | CC: Polyglot |
|---|---|
| `os.pullEvent()` | listeners (`system.on`, stream events); blocking calls wait for their own events |
| `parallel.waitForAny/All` | promises (`Promise.race` / `Promise.all`) or child processes |
| background daemons (`rednet.run`) | services (M3), listeners in the program |
| `os.startTimer` / `sleep` | `setTimeout`, `system.sleep(ticks)`, `timers/promises` |
