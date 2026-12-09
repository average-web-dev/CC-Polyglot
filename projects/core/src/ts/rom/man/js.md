## Input

Each line is run when its brackets, strings and comments are closed; until then the prompt is `...`. The value of the
last statement is printed with `util.inspect` and kept in `_`, an error in `_error`. A promise is waited for and its
value printed. Blocking calls (`require('system').sleep(20)`, peripherals, `turtle.dig()`) work anywhere.

Variables, functions and `let` / `const` declarations stay for the following lines, in the REPL's own scope: they are
not globals, and other programs never see them; neither do new names assigned without a declaration (`x = 1`).
Assigning a global that exists already (`console = 1`, `Math.PI = 3`) changes it, though, for every program of the
computer. `const` can be assigned again in the REPL. `require('./x')` loads from the working directory, and so do
`import` declarations (`import { basename } from 'path'`, `import * as m from './m.js'`), whose names stay like
variables. The input runs as it is, without Babel: on Rhino `class` and `async` / `await` do not work; on GraalJS
everything does, `await` at the top level included.

Lines typed while an input runs wait for it. An error thrown later by a callback an input left behind (a
`setTimeout`, an event listener) ends `js`, as it would end any program.

## Commands

`.help`, `.break` (leave an unfinished input), `.clear` (forget every variable), `.load <file>` (run a file),
`.save <file>` (write this session's inputs to a file), `.exit`.

## Keys

Tab completes names, properties after a `.` and module names in `require('`. Up and Down browse the history, which is
kept in `~/.js_history`. Ctrl+C clears the line, or stops an input that blocks (a `sleep`, a pending promise, a
program it runs, which is ended first) and drops the lines typed meanwhile; twice on an empty line it exits, as
Ctrl+D does. A loop that never blocks (`while (true) {}`) cannot be stopped, as keys
only arrive between the computer's events: after a few seconds the computer stops with "Too long without yielding".

There is no `node` command; an entry `"node": "js"` in the `aliases` of /etc/bash.json adds one.
