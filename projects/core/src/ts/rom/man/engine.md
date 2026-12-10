## Engines

A computer runs its programs on GraalJS: every program is a process with a context of its own and native ES modules.
Code waits with the `/promises` modules and `async` / `await` (top-level `await` included); a blocking call blocks only
its own process.

Mozilla Rhino, the engine of earlier versions, was removed (Phase 18.7): a computer that chose it boots with GraalJS.
`engine` shows the engine the computer runs on and the one it boots with next; `graaljs` and `default` (the server's
`default_engine`) are the choices left. A choice takes effect at the next boot: run `reboot`, or choose with `-r`. A
server operator can also choose for a computer with `/ccpolyglot engine`.
