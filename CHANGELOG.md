<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Changelog

## 0.1.0

The first version of CC: Rhino under its own name (#76).

- **Own namespace:** the mod id is `cc_rhino` (Java packages `dev.averagewebdev.ccrhino`, Maven group
  `dev.averagewebdev.ccrhino`). Every block, item, data pack, network and config id is `cc_rhino:…`; the command is
  `/ccrhino`, the world save folder `cc_rhino/`, the config files `cc_rhino-server.toml` / `cc_rhino-client.toml`.
- **Runs next to CC: Tweaked:** CC: Rhino shares nothing with CC: Tweaked, so both mods can be installed in one
  instance and both kinds of computer work in one world, with separate files and ids.
- **Converting items:** with both mods installed, the crafting recipes they share (computers, turtles, pocket
  computers, monitors, modems, cables, disk drives, printers, speakers, disks) may give either mod's item. Put an item
  alone into the crafting grid to turn it into the other mod's item. Only unused items convert; the result keeps the
  item's name and colour. Items with state that cannot move between the mods (a computer or disk id, turtle upgrades
  or fuel, pocket upgrades) do not convert.
- **No world migration:** computers, turtles and other blocks placed with earlier builds of CC: Rhino (which used the
  `computercraft` ids) are not carried over. There is no migration from CC: Tweaked worlds either.
- **The Lua ROM is gone:** the legacy Lua ROM is no longer shipped. The last commit that has it is tagged
  `lua-rom-last`.
- **Treasure disks are removed:** they had no content without the Lua ROM.
- **Native modules are the ROM's (#78):** only the ROM's libraries can `require('internal/…')`; for programs these
  modules do not exist (`MODULE_NOT_FOUND`). Programs use the public modules and the web-standard globals instead,
  e.g. `TextEncoder` / `atob` / `Uint8Array.fromBase64` and `audio/dfpwm` rather than `internal/codec`, and `fetch` /
  `WebSocket` rather than `internal/http`. Nothing but the ROM can be mounted inside `/rom`.
