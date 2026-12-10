## Functions

Generated from the declarations of the native module `internal/pty`.

- `create(columns?: number, rows?: number): TtyHandle`: Create a virtual TTY: not attached to a device, its output is read from stdout/stderr and its input written to stdin.
- `createPipe(capacity?: number): PipeHandle`: Create a pipe, as for a pipeline or a child's stdio: what is written to it is read at the other end, and end() closes it (readers get end of input once the buffered data is read).
