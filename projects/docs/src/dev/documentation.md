<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# The documentation website

This website is a [VitePress](https://vitepress.dev/) site in `projects/docs`. The guides, the tutorials and the pages
under `reference/` and `dev/` are written by hand. The [API](../api/) and [program](../programs/) references are made from
the sources and checked against them.

```sh
./gradlew :docs:buildDocs     # the site → projects/docs/build/site (fails on a dead link)
./gradlew :docs:test          # build it and run every check below
npm run docs:api              # after the types or the ROM changed: the models the dev server reads
npm run docs:dev              # serve the site with live reload
```

`npm run docs:api` needs the types package and the ROM built (`./gradlew :types-package:typesPackage
:core:transpileTypeScript`); Gradle does all of it on its own.

## Code on the other pages

The switch also applies to the guides and the reference: every ` ```ts ` block is shown as JavaScript (its types
stripped, as in the API examples) or as TypeScript (`codeLanguagesPlugin` in `.vitepress/api.mts`). A block of
another language of the site right after it (only blank lines between) is its twin: a ` ```lua ` block after a
` ```ts ` block is what Lua shows. A language without a twin sees the TypeScript block, marked "No Lua version of
this example yet". Lua's twins count from 1 where JavaScript counts from 0. Other blocks (` ```js `, ` ```sh `, …)
and the blocks of a `::: code-group` are shown as written. A page about TypeScript itself
keeps its blocks as they are with `languageSwitch: false` in its front matter (`guide/editor.md`).

## The API reference

The API pages say what a module and each of its members do **independent of the language**. Below every member, a
block per language shows its names, signatures and examples, and the switch in the nav bar picks the language
(remembered in the browser, or `?lang=ts` in the URL). Three sources make a page:

| Source | Written | Contents |
| --- | --- | --- |
| `src/api/<module>.md` | by hand | the module's introduction and a section per member: what it does, in words |
| `build/api/<language>.json` | generated | per module and member: the forms, signatures and types in that language |
| `lang/<language>/<module>.md` | by hand, optional | per member: examples and notes for that language |

### The neutral pages
A page is a module (`src/api/<module>.md`) or one of its large classes (`src/api/<module>/<Class>.md`):

```md
---
module: fs
group: Files and settings
---

# fs

What the module is for, and what all its members have in common.

## readFile {#readFile}

Reads the whole content of a file. Without an encoding the result is bytes, with one it is text.
```

Every member is a `##` heading with its id as the anchor: the member's name, `Class.member` for a member of a class
(`{#Term.setCursorPos}`). The text describes what happens, in words. Signatures, names of parameters and code belong
to the languages. Headings below `##` are free.

### Data shapes
The objects a member takes or returns (`FsStats`, `FsReadFileOptions`, `ProcessInfo`) are members too, of kind
`shape`, on the page of the module whose type file declares them (else of the first module that uses them). Their
section says what the object is for and lists every field as a list item that starts with the field's name in code
font, its type in words and what it holds:

```md
## PathParts {#PathParts}

The parts of a path, as `parse` returns them and `format` takes them.

- `dir` (string): the directory, without a trailing `/`.
- `ext` (string): the extension, with its dot; empty when there is none.
```

A data shape may have methods that only answer a question about it (`isFile()` of `FsStats`): they are listed as
fields, with their parentheses. Field names stay in code font: they are the keys of the data, the same in every
language. The language blocks show
the shape as declared (an interface in TypeScript, a JSDoc `@typedef` in JavaScript). The details of items, blocks and
entities are described on their reference pages instead (`REFERENCE_SHAPES` in `scripts/api-pages.mjs`).

Besides the modules there are pages for the globals (`globals.md`), the native events (`events-native.md`) and the
device types (`devices/<type>.md`).

### The language models
`scripts/extract-ts.mjs` (`:docs:extractApi`) reads the `@cc-polyglot/types` package with the TypeScript compiler,
the same types an editor sees. It groups the forms of one operation under one member: `fs.readFileSync`, the
callback form `fs.readFile` and `fs/promises.readFile` are all `readFile`. The id of a form is its `@docId` JSDoc tag
if it has one, else its name without `Sync`. A class's static members, what its constructor interface declares
besides `new` (`TTY.from`, `Vector.UP`), are members of the class like its methods. It follows the members' parameter and return types, and the properties
of what it finds, to the object types of the package that are no class and no module value. One with fields only
(and methods that only answer a question about it) is a data shape; any other (`ChildProcess`, `TtyHandle`,
`StoredValue`) is described like a class: a section for the type, one per member (`{#ChildProcess.kill}`), and a page
of its own from 12 members on. A type that a class extends is described by the class (`TtyReadStream` by tty's
`ReadStream`); the promise flavour of a type (`TtyHandlePromises`) gives the promise forms of its members. JavaScript is printed from the same model: its signatures as JSDoc, its
examples as the TypeScript examples without their types.

Lua's model comes from its LuaLS stubs: `scripts/extract-lua.mjs` reads them (`build/lua/lua.json`, which the parity
check compares), and `scripts/lua-api.mjs` lays that out as the TypeScript model lays out the same members, by the
parity check's rules: the forms of `x/async` join the members of `x` (shown as "In a task"), `C.new` is the class
`C`, a member Lua names differently (`renamed` in `parity-exceptions.json`) keeps JavaScript's id, and a data shape or
object is placed on the module where TypeScript has it. What Lua does not have gets a note instead of a block, with
the reason of its exception (`missing` in the model). Lua's blocks show LuaLS annotations (`---@param`, `---@return`,
`---@class`) above the call; methods take `:`. `scripts/extract-api.mjs` (`:docs:extractApi`) writes both models.

### The fragments
`lang/ts/<module>.md` has the same anchors as the neutral page. What a section holds is shown in the member's
TypeScript and JavaScript blocks. Examples are written in TypeScript; the JavaScript block gets them without the
types. `lang/lua/<module>.md` holds Lua's examples, written by hand; they count from 1. The section `{#_intro}` belongs to the page's introduction.

### Another language
A language is a model and its fragments: `build/api/<language>.json` (the format of `ts.json`: modules → members →
forms, with `"language"` and `"label"`) and `lang/<language>/`. The site shows every model it finds in `build/api`,
and the switch offers each. A language added by an addon mod brings its own backend that writes the model. The
neutral pages stay as they are: a member that only one language has says so in the other languages' blocks.

### Seeding
`npm run docs:seed-api` writes a page for every module that has none and a section for every member that has none,
from what the sources already say (the module's man page, the Javadoc and JSDoc of the members). Code goes to the
TypeScript fragments. Each seeded part is marked `<!-- seed -->`: rewrite it in neutral words and remove the marker.
Text that is not seeded is never changed; `--refresh` writes a page again only if nothing of it was edited yet.

## The program reference
`scripts/extract-programs.mjs` (`:docs:extractPrograms`) collects every program of the ROM's command manifest
(`/rom/commands.json`, from each program's `defineCommand`), the builtins of bash and the man pages. Each becomes a
page under `/programs/` with what `--help` prints and the man page below it. There is nothing to write here: change
the program's definition or its man page (`projects/core/src/ts/rom/man/<program>.md`).

## The checks
`:docs:test` (part of `check` and of `test`, so CI runs it) builds the site and runs:

- `checkApiDocs` (`scripts/check-api.mjs`): every module and member of every language has its section, and no
  section or fragment describes something no language has; a shape's section lists exactly its fields; no man page
  without a program; no page title gets a member section's id (a member named as its module: VitePress refuses the
  duplicate, so the title takes `{#_title}`, as the seed writes it). Seeded sections are counted as a warning.
- `checkDocs` (`scripts/check-snippets.mjs`): every `ts` / `js` code block of the pages and fragments type-checks
  against the types package. Mark a block that is not meant to compile `no-check` (` ```js no-check `); give one that
  another block imports a file name (` ```js file=lib/banner.js `).
- `checkLuaDocs` (`scripts/check-lua-snippets.mjs`): every ` ```lua ` block of the pages and fragments parses as Lua
  5.2 (Cobalt's dialect; `luaparse`), and what it takes from our modules exists in Lua's API (`build/lua/lua.json`):
  `require('x')` names one of our modules or one of Lua's own, and `m.member` / `m:member` of a module bound with
  `local m = require('x')` is a member of it. Mark a block that is not meant to be checked `no-check`, with the reason
  in the text (Lua code Cobalt runs but `luaparse` rejects). The tutorials (`src/tutorials/`) give every TypeScript
  block a Lua twin; a page that cannot have one yet, because Lua lacks a module it uses, is listed in
  `lua-twin-exceptions.json` with the reason, a list that may only shrink. Its note for Lua readers goes into a
  `<div class="lang-only" data-lang="lua">`, which only that language shows.
- `checkExamples` (`scripts/check-examples.mjs`): every member of a language (a function, class, property or event)
  has an example in that language's fragment: a code block of the language in its section (` ```ts ` for TypeScript
  and JavaScript, ` ```lua ` for Lua). `example-exceptions.json` lists the members still `missing` one, a list that
  may only shrink (`--prune` removes the entries that have an example now), and the `excused` ones with the reason
  (described by another member's example, or nothing a program calls). Write examples that a program would really
  contain, short, and counting from 0 in JavaScript and from 1 in Lua.
- `checkParity` (`scripts/check-parity.mjs`, Q31 of 20.L): Lua has JavaScript's modules and members, member by
  member, the data shapes and objects by name across modules. Lua's side comes from its LuaLS stubs
  (`scripts/extract-lua.mjs` → `build/lua/lua.json`: the checked-in stubs of the natives and the hand-written ones in
  `projects/core/src/lua/types/`). Mapping: Lua's `x/async` is the async form of `x`, `C.new` is the class `C`, a
  property is a field. Differences need an entry with its reason in `parity-exceptions.json` (a module, a member
  `<module>#<member>`, which for a class also covers its members, a type `types#<Type>[.<member>]`; a module Lua has
  no counterpart of, `globals`, needs each member mapped or excused on its own), a member Lua
  names differently (`end` → `close`) an entry in `renamed`; the list may only shrink, a stale entry fails. Since L6
  Lua gives JavaScript's capabilities in Lua's form (the user's guideline of 2026-12-14): a JS member that Lua covers
  with members of other names or modules (`globals#structuredClone` → `util#deepcopy`) has a `mapped` entry with the
  Lua members and a sentence. The JS member then counts as present, the Lua members as JS's (a Lua module whose
  members are all targets needs no exception); every target must exist, and a key or target naming a class or type
  covers its members. The page of such a member says "In Lua:" with the Lua members instead of "Not available".
- The build itself fails on a link to a page that does not exist.

## Publishing
The `docs.yml` workflow builds the site and publishes it to GitHub Pages, for every published release and when
started by hand (Actions → Documentation → Run workflow). A release builds the site of its tag, a run by hand that of
the branch it was started on.

GitHub Pages deploys through the environment `github-pages`, which by default accepts only the default branch. For the
releases, its deployment branches and tags (Settings → Environments → github-pages) need a rule for the release tags
(`v*`). A release published by a workflow with `GITHUB_TOKEN` starts no workflow, so releases are published by hand or
with another token.
