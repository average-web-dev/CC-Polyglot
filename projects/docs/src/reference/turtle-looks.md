---
title: Turtle looks
description: "How items look on a turtle, from resource packs: models for an item in the turtle's hands, on its back and around its body."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Turtle looks
A turtle draws the items in its hands the way the item draws itself: a tool flat at the turtle's side, a block as a
small copy of the block. An item can have a **look** of its own instead, such as the slabs CC: Polyglot draws for a
shulker box or the tank in a turtle's hand.

Modules show on the turtle too. Each module slot is a small button on the turtle's head with the module's icon on it.
The first module that holds items (a shulker box, a backpack of another mod) is also worn on the turtle's back: as the
box of its look, or else the item as an item frame would show it, flat over the turtle's backpack. A module whose look
has a `body` changes the whole turtle: the first of them, by slot, is drawn instead of the turtle's own body.

Looks are part of the resources, so a resource pack or another mod can give any item one, also for items of mods that
are not installed (the file is then never used). A look is a JSON file named after its item:

```
assets/cc_polyglot/turtle_looks/<item namespace>/<item path>.json
```

The look of `mymod:copper_drill` is `assets/cc_polyglot/turtle_looks/mymod/copper_drill.json`. A resource pack higher
in the list replaces a look of a pack below it. Looks are read together with the models, so a change shows after the
resources are reloaded (F3 + T).

```json
{
  "hand": { "left": "mymod:block/turtle_drill_left", "right": "mymod:block/turtle_drill_right" },
  "back": "mymod:block/turtle_drill_back"
}
```

An energy cube that shows its frames around the turtle and itself inside:

```json
{
  "body": { "model": "mymod:block/turtle_cube_frames", "inner": "item" }
}
```

| Field | What it does |
|---|---|
| `hand` | The models of the item in the turtle's `left` and `right` hand, in the turtle's block space (0–16, as a block model), drawn instead of the item. |
| `back` | The model of the item worn on the turtle's back, in the same space. The turtle's own backpack is at (3, 6, 13)–(13, 13, 15); a back model covers it. Used only for an item that holds items. |
| `body` | Makes the item, as a module, change the whole turtle. `model` is drawn instead of the turtle's body, which is (2, 2, 2)–(14, 14, 13). `inner` is `item` (the default: the item itself fills the body, through its own renderer, so it animates) or `none`. The hands, the module buttons and the back stay. |

Every field is optional; an item without a field is drawn the usual way there. A broken file is reported in the log
and skipped.

The models are ordinary block models. CC: Polyglot's slabs are a good starting point: their parents are
`cc_polyglot:block/turtle_upgrade_base_left` and `_right` for the hands and `cc_polyglot:block/turtle_back_base` for
the back, which each take one `texture`.
