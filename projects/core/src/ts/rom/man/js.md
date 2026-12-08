## Input

Each line is run when its brackets, strings and comments are closed; until then the prompt is `...`. The value of the
last statement is printed with `util.inspect` and kept in `_`, an error in `_error`. A promise is waited for and its
value printed. Blocking calls (`require('system').sleep(20)`, peripherals, `turtle.dig()`) work anywhere.

Variables, functions and `let` / `const` declarations stay for the following lines, in the REPL's own scope: they are
not globals, and other programs never see them. `const` can be assigned again there. `require('./x')` loads from the
working directory. The input runs as it is, without Babel: `class` and `async` / `await` do not work.

## Commands

`.help`, `.break` (leave an unfinished input), `.clear` (forget every variable), `.load <file>` (run a file),
`.save <file>` (write this session's inputs to a file), `.exit`.

## Keys

Tab completes names, properties after a `.` and module names in `require('`. Up and Down browse the history, which is
kept in `~/.js_history`. Ctrl+C clears the line, or stops an input that blocks (a `sleep`, a pending promise); twice
on an empty line it exits, as Ctrl+D does. A loop that never blocks (`while (true) {}`) cannot be stopped, as keys
only arrive between the computer's events: after a few seconds the computer stops with "Too long without yielding".

There is no `node` command; an entry `"node": "js"` in the `aliases` of /etc/bash.json adds one.
