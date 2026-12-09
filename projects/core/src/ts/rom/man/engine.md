## Engines

A computer runs its programs on one of two JavaScript engines:

- `rhino`: Mozilla Rhino. All programs of the computer share one JavaScript realm. Blocking calls look synchronous
  everywhere, and `parallel` and `async.unwrap` work.
- `graaljs`: GraalJS. Every program is a process with a context of its own and native ES modules. Use the `/promises`
  modules and `async` / `await` instead of `parallel` and `async.unwrap`, which only exist on Rhino.

Without a choice of its own the computer boots with the server's default (`default_engine` in the server config). A
choice takes effect at the next boot: run `reboot`, or choose with `-r`. A server operator can also choose for a
computer with `/ccrhino engine`.
