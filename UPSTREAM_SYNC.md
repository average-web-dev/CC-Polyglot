# Upstream sync (CC: Tweaked → CC: Polyglot)

What we take over from upstream [`cc-tweaked/CC-Tweaked`](https://github.com/cc-tweaked/CC-Tweaked) and what we leave.
We do not merge upstream: our packages (`dev.averagewebdev.ccpolyglot`), mod id, runtime (JavaScript on GraalJS instead of Cobalt/Lua) and
build differ too much. Fixes are ported commit by commit, from the **1.21 form** of each change (a `mc-1.20.x` commit
merged forward often looks different on `mc-1.21.x`).

## State

| | |
|---|---|
| Fork point | `95d4b99b1` (2026-05-27, `git merge-base master refs/upstream/mc-1.21.x`) |
| Last reviewed | `d81f7c8ce` on `mc-1.21.x` (2026-11-20, CC:T 1.122.0), plus `886305a94` from `mc-1.20.x` |
| Synced on | 2026-12-08, branch `feature/upstream-sync` |

Next review: everything after `d81f7c8ce` on `mc-1.21.x`, and the `mc-1.20.x` commits not yet merged forward.

```sh
git fetch https://github.com/cc-tweaked/CC-Tweaked.git \
    '+refs/heads/mc-1.21.x:refs/upstream/mc-1.21.x' '+refs/heads/mc-1.20.x:refs/upstream/mc-1.20.x'
git log --no-merges d81f7c8ce..refs/upstream/mc-1.21.x
git log --no-merges refs/upstream/mc-1.21.x..refs/upstream/mc-1.20.x
# the 1.21 form of a change, rewritten to our packages:
git diff 95d4b99b1 refs/upstream/mc-1.21.x -- <dan200 paths> | sed 's#dan200/computercraft#dev/averagewebdev/ccpolyglot#g; s#dan200\.computercraft#dev.averagewebdev.ccpolyglot#g'
```

No remote is added; the refs live under `refs/upstream/*`. Never push to or open issues against upstream.

## Taken (2026-12-08)

| Area | Upstream | Our change |
|---|---|---|
| HTTP security | d1bfb2571, 27137c67f, a76220b39, b250bfffb, 886305a94 | `$private` deny rule: IANA special-purpose ranges (`HostRange`), RFC 8215 NAT64, IPv6 documentation ranges; IPv4-mapped / -compatible / Teredo / 6to4 addresses checked against the IPv4 rules; CIDR parsed with `lastIndexOf('/')` |
| HTTP | 358a6e626 (Java half) | Methods must match `[A-Z_-]{1,32}`, `CONNECT` is rejected (`HTTPAPI.getMethod`) |
| Packets | 74bfed2d1, cc592a623 | `UploadFileMessage` limits slices and checks sizes against the readable bytes, sends without touching the shared buffer; `byteBuffer(limit)` off-by-one (a 512-character paste disconnected the player) |
| Computer | 39315f55e, a5b78b164 | Start debouncing moved into `ComputerExecutor` (`queueDelayedStart`); shutdown clears a pending start (open/close/open the GUI + shutdown restarted the computer). Tests: `ComputerTest.testTurnOnShutdown`, `MockComputerScheduler`, `MockMachine` |
| Computer | 93e4ecd35, 1a7f9ce99 | Redstone output pushed on the first tick; position set in `transferStateFrom` |
| Pocket | 6f16cd6b0 (1.21 form), e4bf24ef4, d81f7c8ce, aca072b20 | Crafting normal → advanced closes the old computer; no re-equip swing on reboot / upgrade changes; the map renderer uses the stack's terminal size |
| Pocket (#88, 2026-12-11) | 459f5ac64 | The back peripheral is made once the instance id is on the stack (the holder is valid, so the upgrade can read its data), not in `PocketBrain`'s constructor. Gametest `Pocket_Computer_Test.Turns_on_in_inventory` |
| Loader | 89c686857, f2314178a, e83fdd2d5 | Fabric: `ServerChunkEvents.CHUNK_LEVEL_TYPE_CHANGE` instead of the unregistered `ChunkMapMixin` (monitors froze on unload); `BoundedBlockEntityRenderer` (Entity Culling); monitor / lectern render boxes |
| Blocks | 7b7039c67, c71d486a6, 1d44b99d8 | `turtle.place()` respects "deny item use"; cable break sound once; only the modem part of a cable activates the modem |
| Config (#88, 2026-12-11) | e458382fe (without the banner) | NeoForge's config screen (`CCPolyglotClient`, `http.rules` left out); a config entry's NeoForge translation key is its path (it was built from the group records), so it matches the generated `en_us.json`; the screen's title and per-file keys translated |
| WebSocket | 5f69f7acd (adapted) | `close(code?, reason?)` runs the closing handshake: sends a close frame, `send` fails at once, `websocket_closed` carries the server's answer (1005 for a frame without a code), or 1006 after 5 s without one. The ROM `WebSocket` follows the WHATWG states (`CLOSING`, `wasClean`); a program that ends closes its sockets with 1001. The request handle's `close()` still drops a pending connection without a handshake. The GC part (`GlobalCleaner`) was not taken: our `registerCleanable` stays |
| Inventories (#86) | 9b3f3f261, b0942c9fa, 9f27bcff6 (folded into `FabricItemContainer`), cc0085482 (generic targets in `GenericMethod`, needed by the inherited `AbstractInventoryMethods` methods) | `ItemContainer` replaces `ContainerTransfer`; `AbstractInventoryMethods` holds the inventory logic for both loaders; Fabric storages without slots count their views as slots. Our loaders keep their own peripheral lookup (upstream's 807ab862b peripheral targets are not taken) |
| Turtle storage (#86), equipment (#81) | 038f49fa9, e49896848, 17e05202b (Fabric write-back part), e3df4df01 (adapted); 5c6e8e434 in part | First as one upgrade per shulker-box colour; since #81 a single `cc_polyglot:equipment` upgrade for every item that holds items, fluids or energy, with the `turtle_equipment` peripheral (our own design over the generic `inventory` / `fluid_storage` / `energy_storage` methods). From 5c6e8e434 (upgrade API rework) only the item kept with the upgrade: `UpgradeData`'s `item` field and codecs, `UpgradeHandle`, `AbstractTurtleUpgrade.StackAware`, `UpgradeType.simpleWithCustomIngredient`, `ItemOrIngredient`; plus our `UpgradeBase.isUpgradeItem` and `LegacyTurtleUpgrades` (old box / tank upgrades rewritten on load). Models: the vanilla `block/<colour>_shulker_box` textures and our tank model, other block items a small copy of their model, other items flat. 17e05202b's chunk-load fix does not apply (our `TurtleBrain` sets the peripherals in `setupComputer`). Fabric: Fabric API's `ContainerComponentStorage` gives an empty slot the capacity 1, so `PlatformHelperImpl` wraps its slots to insert the rest. Our own: `excavate` / `stripmine` use the boxes (`internal/turtle_stash`) |
| ROM ideas (#87) | 11d5f1a0b, 27f3e82d8, d449cbc3e, 53f7fbd03 (ideas only) | Property tests for the GPS trilateration (`src/test/ts/stdio/net.ts`); an `snbt` module (`parse` / `stringify` as 1.21.1's `TagParser` reads SNBT, values as the details' `nbt`); the docs site's reference pages `datapacks.md` and `errors.md`. 15a5e776c (`parallel` groups that grow while waited for) does not apply: `parallel` is gone since Phase 18, concurrency is promises and processes |
| Creative tab (2026-12-11) | f2161f076, c8b3f6af2 (pocket computers only) | Pocket computers come with every registered upgrade, our own and other mods' (sorted by id, as c8b3f6af2), all in our tab, not only in the search tab; recipe mods get them from the tab, so `RecipeModHelpers.getExtraStacks` only adds the upgraded turtles. Turtles are shown without upgrades only (user decision): they are easy to equip, and the equipment and generic tool upgrades take any suitable item |

## Not taken

- **Optional:** Curios / Trinkets, library bumps, HTTP internals, HTTP traffic tests, `mc-26.x` ideas → #88.
- **Skipped for good** unless the area is reworked:
  - Upgrade API rework and its crash fixes (5c6e8e434 apart from the item kept with the upgrade, see above;
    4f07d2d02, d5d8fc291, ea8b744ec, 75d794801, 7e8ede217, 0d9a12179, e3b26c841): new addon API; our `UpgradeManager`
    keeps no stack, so #2533 cannot happen. Only for #33.
  - Peripheral targets API (807ab862b): #33.
  - `TurtlePlaceCommand` cleanup (d37793d29, 2026-12-11; proposed, user to confirm): not only readability, the entity
    search moves from the block in front to the turtle's position; little gain.
  - HTTP internals refactors (7c60ed109, 5dcbdced1, f0cfd0929, 832800bab, 34631dd41, 2eec02fd6, 2ec32a577): see #88.
  - Build / CI / static analysis / TeaVM (`buildSrc` → `build-logic`, NullAway, ErrorProne, …): our build differs.
  - Lua ROM, Cobalt, Lua tests; docs, changelogs, translations, version bumps; test-only commits.
- `UpgradeManager` crash fix: not applicable (see above).
