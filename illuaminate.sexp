; -*- mode: Lisp;-*-

; SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
;
; SPDX-License-Identifier: MPL-2.0

(sources
  /doc/
  ; TODO(polyglot): /projects/common/build/docs/luaJavadoc/ removed — the cct-javadoc doclet does not yet
  ; understand this fork's @ScriptFunction / api.scripting rename, so luaJavadoc is disabled.
  /projects/web/src/frontend/mount)

(doc
  ; Also defined in projects/web/build.gradle.kts
  (destination /projects/web/build/illuaminate)
  (index doc/index.md)

  (site
    (title "CC: Tweaked")
    (logo projects/common/src/main/resources/pack.png)
    (url https://tweaked.cc/)
    (source-link https://github.com/cc-tweaked/CC-Tweaked/blob/${commit}/${path}#L${line})

    (styles  /projects/web/build/rollup/index.css)
    (scripts /projects/web/build/rollup/index.js)
    (head doc/head.html))

  (module-kinds
    (peripheral Peripherals)
    (generic_peripheral "Generic Peripherals")
    (event Events)
    (guide Guides)
    (reference Reference))

  (library-path
    /doc/stub/
    ; TODO(polyglot): luaJavadoc output removed (see note above). Java-defined API docs will not resolve. The Lua ROM
    ; left the repository in M11 (tag lua-rom-last).
    ))

(at /
  (linters
    syntax:string-index
    doc:docusaurus-admonition
    doc:ldoc-reference

    ;; It'd be nice to avoid this, but right now there's a lot of instances of
    ;; it.
    -var:set-loop

    ;; It's useful to name arguments for documentation, so we allow this. It'd
    ;; be good to find a compromise in the future, but this works for now.
    -var:unused-arg)

  (lint
    (bracket-spaces
      (call no-space)
      (function-args no-space)
      (parens no-space)
      (table space)
      (index no-space))

    (allow-clarifying-parens true)

    ;; colours imports from colors, and we don't handle that right now.
    ;; keys is entirely dynamic, so we skip it.
    (dynamic-modules colours keys _G)

    (globals
      :max
      _CC_DEFAULT_SETTINGS
      _HOST
      ;; Ideally we'd pick these up from bios.lua, but illuaminate currently
      ;; isn't smart enough.
      sleep write printError read rs)))

;; We disable the unused global linter in our documentation stubs.
(at /doc/stub/
  (linters -var:unused-global)
  (lint (allow-toplevel-global true)))

(at /projects/web/src/frontend/mount/expr_template.lua (lint (globals :max __expr__)))
