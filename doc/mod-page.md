<!--
SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# ![CC: Polyglot](https://raw.githubusercontent.com/average-web-dev/CC-Polyglot/HEAD/projects/docs/src/public/logo.png) CC: Polyglot
CC: Polyglot adds programmable computers, turtles and more to Minecraft, and you program them in **JavaScript or
TypeScript**. It is a fork of [CC: Tweaked], which continues the much-beloved [ComputerCraft]. Its Lua runtime is
replaced by [GraalJS], a fast, modern JavaScript engine.

CC: Polyglot is an independent fork and is not affiliated with or endorsed by the CC: Tweaked or ComputerCraft teams.

## Features
- **Modern JavaScript:** ES modules, `async` / `await`, classes and everything else up to ES2024, running natively
  and fast on GraalJS. Write TypeScript in your editor: the npm package `@cc-polyglot/types` gives VS Code, WebStorm
  and other editors the types and documentation of every module.
- **Node.js-style APIs:** `fs`, `path`, `events`, `child_process`, `readline`, timers, `process` and `console` work
  like in Node.js. Web standards such as `fetch`, `WebSocket`, `URL` and `TextEncoder` are built in.
- **A Linux-like system:** every computer boots into a shell (bash) with pipes, redirects, job control and Tab
  completion. Programs run as real processes with signals (Ctrl+C, Ctrl+Z) and services. The ROM brings the usual
  tools (`ls`, `cat`, `grep`, `less`, `man` and more) and the editors `vi` and `edit`.
- **Turtles** move about the world, dig, build and fight, and they can now equip any tool, item storage or fluid tank.
- **Peripherals:** play sounds and music with speakers, draw text and pixel graphics on monitors, connect computers
  with modems (with DNS-like hostnames and GPS), and read and move the items, fluids and energy of other mods' blocks.

![A turtle tunnelling in Minecraft.](https://raw.githubusercontent.com/average-web-dev/CC-Polyglot/HEAD/projects/docs/src/public/images/turtle.png)

![A chest's contents being read by a computer and displayed on a monitor.](https://raw.githubusercontent.com/average-web-dev/CC-Polyglot/HEAD/projects/docs/src/public/images/peripherals.png)

## Lua and other languages
JavaScript is the first language. **Lua** is planned as the second built-in language. Further languages are meant to
come as addon mods that register with CC: Polyglot's API.

## Next to CC: Tweaked
CC: Polyglot has its own namespace (mod id `cc_polyglot`, command `/ccpolyglot`), so it can be installed next to
CC: Tweaked, and both kinds of computer work in one world. Worlds are not migrated between the two mods: existing
CC: Tweaked computers and their Lua programs stay as they are.

## Status
CC: Polyglot is at an early stage and changes quickly. Expect APIs to change between versions.

## Documentation and feedback
The [documentation] has guides to getting started, writing programs and setting up a server. In game, `man <program>`
and `man <module>` describe every program and module.

CC: Polyglot lives on [GitHub]. Bug reports and feedback are welcome as [issues][bug]; outside pull requests are not
accepted yet.

[CC: Tweaked]: https://github.com/cc-tweaked/CC-Tweaked "CC: Tweaked on GitHub"
[ComputerCraft]: https://github.com/dan200/ComputerCraft "ComputerCraft on GitHub"
[GraalJS]: https://www.graalvm.org/javascript/ "GraalJS"
[documentation]: https://average-web-dev.github.io/CC-Polyglot/ "The CC: Polyglot documentation"
[GitHub]: https://github.com/average-web-dev/CC-Polyglot "CC: Polyglot on GitHub"
[bug]: https://github.com/average-web-dev/CC-Polyglot/issues
